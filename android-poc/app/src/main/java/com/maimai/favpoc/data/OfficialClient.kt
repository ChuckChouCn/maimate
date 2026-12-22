package com.maimai.favpoc.data

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.Adler32
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * 官方服务器（华立）扫码登录与全量成绩读取。
 *
 * 两个阶段：
 * 1. 二维码（SGWCMAID… / wq.wahlap.net 链接）→ ai.sys-allnet.cn，换 userId + 临时 token；
 * 2. 用 token 登录 maimai-gm.wahlap.com，读取玩家资料与 GetUserMusicApi 全量成绩。
 *
 * 协议来自公开逆向资料；二维码与 token 都只在本机内存中使用，不落盘、不上传。
 */
data class OfficialImport(
    val prober: ProberRow,
    val scores: List<ScoreRow>,
)

data class OfficialSyncSummary(
    val scoreCount: Int,
    val rating: Int,
    val lxnsTokenPresent: Boolean,
    val lxnsChanged: Int,
    val lxnsSkipped: Int = 0,
    val lxnsProfileSynced: Boolean,
    val lxnsError: String?,
)

object OfficialClient {
    private const val QR_ENDPOINT = "https://ai.sys-allnet.cn/wc_aime/api/get_data"
    private const val QR_SIGN_KEY = "XcW5FW4cPArBXEk4vzKz3CIrMuA5EVVW"

    private const val BASE_URL = "https://maimai-gm.wahlap.com:42081/Maimai2Servlet/"
    private const val DEFAULT_RUNTIME_PATH = "mE2s3Jhd/"
    private const val OBFUSCATE_PARAM = "8bF76dE9"
    private const val API_SUFFIX = "MaimaiChn"
    private const val MAI_ENCODING = "1.55"

    /** 机台要求两次请求之间至少间隔约 1.2 秒，否则会返回空响应。 */
    private const val REQUEST_INTERVAL_MS = 1200L

    // 机台身份。公开工程里的通用默认值；只用于读取，不写回机台。
    private const val CHIP_ID = "A63E-01E11890000"
    private const val CLIENT_ID = "A63E01E1189"
    private const val REGION_ID = 8
    private const val PLACE_ID = 3496

    // 1.55 的 AES-256 密钥。密钥随版本更换，写错时服务端只会回 HTTP 500。
    private val AES_KEY = "FKM2JX:VjZNK6hc:A0<JU:i5oR7LA]9W".toByteArray(Charsets.UTF_8)
    private val AES_IV = "F>;24DjU9W6ZsRH[".toByteArray(Charsets.UTF_8)
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("yyMMddHHmmss", Locale.US)

    private val COMBO_NAMES = listOf(null, "fc", "fcp", "ap", "app")
    private val SYNC_NAMES = listOf(null, "fs", "fsp", "fsd", "fsdp", "sync")

    /**
     * 完整同步：二维码兑换 → 登录 → 读取资料与全量成绩 → 登出。
     * 阻塞调用，必须在 IO 线程执行。
     */
    fun fetch(qrInput: String, songs: List<Song>): OfficialImport {
        val qr = normalizeQr(qrInput)
        val session = NetworkSession()
        var userId = 0L
        var loginDateTime = 0L
        var shouldLogout = false
        try {
            val (uid, token) = resolveQr(session, qr)
            userId = uid
            session.titleBaseUrl = resolveTitleBaseUrl(session)
            preview(session, userId, token)
            loginDateTime = login(session, userId, token)
            shouldLogout = loginDateTime > 0
            val userData = getUserData(session, userId)
            val details = getAllMusic(session, userId)
            return buildImport(userData, details, songs)
        } finally {
            if (shouldLogout) runCatching { logout(session, userId, loginDateTime) }
            session.close()
        }
    }

    // ------------------------------------------------------------------
    // 二维码
    // ------------------------------------------------------------------

    /** 接受 84 位 SGWCMAID 串、80 位载荷、或微信里的 wq.wahlap.net 链接。 */
    fun normalizeQr(input: String): String {
        var qr = input.trim().replace(Regex("\\s+"), "")
        if (qr.isEmpty()) throw IllegalArgumentException("请先粘贴二维码或选择二维码截图")

        if (!qr.startsWith("SGWCMAID", ignoreCase = true) && qr.contains("/qrcode/req/")) {
            val withScheme = if (qr.startsWith("http://") || qr.startsWith("https://")) qr else "https://$qr"
            val path = runCatching { URI(withScheme).path }.getOrNull().orEmpty()
            val marker = "/qrcode/req/"
            val start = path.indexOf(marker)
            if (start >= 0) {
                val segment = path.substring(start + marker.length).substringBefore(".html")
                if (segment.startsWith("MAID", ignoreCase = true) && segment.length == 80) {
                    qr = "SGWC$segment"
                }
            }
        }

        if (!qr.startsWith("SGWC", ignoreCase = true) &&
            qr.startsWith("MAID", ignoreCase = true) &&
            qr.length == 80
        ) {
            qr = "SGWC$qr"
        }

        val normalized = qr.uppercase(Locale.ROOT)
        if (normalized.length != 84) {
            throw IllegalArgumentException("二维码格式不对：应为 84 位 SGWCMAID 串或 wq.wahlap.net 链接")
        }
        if (!normalized.startsWith("SGWC")) {
            throw IllegalArgumentException("二维码格式不对：缺少 SGWC 前缀")
        }
        if (normalized.substring(4, 8) != "MAID") {
            throw IllegalArgumentException("这个二维码不是舞萌 DX 的登录二维码")
        }
        val payload = normalized.substring(20)
        if (!payload.matches(Regex("[0-9A-F]{64}"))) {
            throw IllegalArgumentException("二维码内容不完整，请重新截图或复制完整链接")
        }
        return normalized
    }

    private fun resolveQr(session: NetworkSession, qr: String): Pair<Long, String> {
        val timestamp = LocalDateTime.now().format(TIME_FORMAT)
        val key = sha256Upper(CHIP_ID + timestamp + QR_SIGN_KEY)
        val body = JSONObject()
            .put("chipID", CHIP_ID)
            .put("openGameID", "MAID")
            .put("key", key)
            .put("qrCode", qr.substring(20))
            .put("timestamp", timestamp)
            .put("titlekey", "SDGB")
            .toString()

        val request = Request.Builder()
            .url(QR_ENDPOINT)
            .header("User-Agent", "WC_AIME_LIB")
            .header("Connection", "Keep-Alive")
            .header("Accept-Encoding", "")
            // 官方接口要求这里不要带 Content-Type，否则会返回 errorID=57。
            .post(body.toRequestBody(null))
            .build()

        val response = session.execute(request)
        response.use {
            if (!it.isSuccessful) {
                throw IllegalStateException("二维码兑换失败：HTTP ${it.code}")
            }
            val text = it.body?.string().orEmpty()
            val json = runCatching { JSONObject(text) }
                .getOrElse { throw IllegalStateException("二维码兑换失败：服务器返回了无法识别的内容") }
            val errorId = json.optInt("errorID", -1)
            if (errorId != 0) {
                throw IllegalStateException(qrErrorMessage(errorId))
            }
            val userId = json.optLong("userID", -1)
            val token = json.optString("token")
            if (userId <= 0 || token.isBlank()) {
                throw IllegalStateException("二维码登录失败：服务器没有返回有效凭据")
            }
            return userId to token
        }
    }

    private fun qrErrorMessage(errorId: Int): String = when (errorId) {
        2 -> "二维码已过期，请在舞萌公众号重新生成（约 10 分钟有效）"
        57 -> "二维码已失效，请重新生成后再试"
        in 1..8 -> "二维码无效或服务器繁忙（错误码 $errorId）"
        else -> "二维码登录失败（错误码 $errorId）"
    }

    // ------------------------------------------------------------------
    // 官方接口
    // ------------------------------------------------------------------

    /**
     * 标题服务器根地址是固定的，但实际接口挂在 GetGameSettingApi 下发的
     * movieServerUri（通常是 mE2s3Jhd/）下。解析失败时退回默认值。
     */
    private fun resolveTitleBaseUrl(session: NetworkSession): String {
        val fallback = BASE_URL + DEFAULT_RUNTIME_PATH
        return try {
            val response = call(
                session,
                "GetGameSettingApi",
                JSONObject().put("placeId", PLACE_ID).put("clientId", CLIENT_ID),
                0,
                baseUrl = BASE_URL,
            )
            val uri = response.optJSONObject("gameSetting")
                ?.optString("movieServerUri")
                .orEmpty()
                .trim()
            if (uri.isEmpty()) fallback else URI(BASE_URL).resolve(uri).toString()
        } catch (_: Exception) {
            fallback
        }
    }

    /** 登录前先取一次资料，服务端会在响应里下发 JSESSIONID 会话 Cookie。 */
    private fun preview(session: NetworkSession, userId: Long, token: String) {
        val body = JSONObject()
            .put("userId", userId)
            .put("segaIdAuthKey", "")
            .put("token", token)
            .put("clientId", CLIENT_ID)
        val response = call(session, "GetUserPreviewApi", body, userId)
        val errorId = response.optInt("errorId", 0)
        if (errorId != 0) {
            throw IllegalStateException("官方登录校验失败（errorId=$errorId），请重新生成二维码后再试。")
        }
    }

    /**
     * 返回本次登录使用的 loginDateTime；0 表示账号已处于登录状态（returnCode=100），
     * 此时不要登出，以免踢掉另一个正在使用的会话。
     */
    private fun login(session: NetworkSession, userId: Long, token: String): Long {
        val now = System.currentTimeMillis() / 1000
        val body = JSONObject()
            .put("userId", userId)
            .put("accessCode", "")
            .put("regionId", REGION_ID)
            .put("placeId", PLACE_ID)
            .put("clientId", CLIENT_ID)
            .put("dateTime", now)
            .put("loginDateTime", now)
            .put("isContinue", false)
            .put("genericFlag", 0)
            .put("token", token)
        val response = call(session, "UserLoginApi", body, userId)
        when (val code = response.optInt("returnCode", -1)) {
            1 -> return now
            100 -> return 0
            else -> throw IllegalStateException(
                "官方登录失败（returnCode=$code）。如果账号正在机台游玩，请先结束游戏再同步。",
            )
        }
    }

    private fun getUserData(session: NetworkSession, userId: Long): JSONObject {
        val response = call(
            session,
            "GetUserDataApi",
            JSONObject().put("userId", userId),
            userId,
        )
        return response.optJSONObject("userData")
            ?: response.optJSONArray("userData")?.optJSONObject(0)
            ?: response
    }

    private fun getAllMusic(session: NetworkSession, userId: Long): List<JSONObject> {
        val details = ArrayList<JSONObject>()
        var nextIndex = 0L
        var page = 0
        do {
            val body = JSONObject()
                .put("userId", userId)
                .put("nextIndex", nextIndex)
                .put("maxCount", 50)
            val response = call(session, "GetUserMusicApi", body, userId)
            val groups = response.optJSONArray("userMusicList") ?: break
            for (i in 0 until groups.length()) {
                val group = groups.optJSONObject(i) ?: continue
                val list = group.optJSONArray("userMusicDetailList") ?: continue
                for (j in 0 until list.length()) {
                    list.optJSONObject(j)?.let(details::add)
                }
            }
            nextIndex = response.optLong("nextIndex", 0L)
            page++
        } while (nextIndex != 0L && page < 100)
        return details
    }

    private fun logout(session: NetworkSession, userId: Long, loginDateTime: Long) {
        val body = JSONObject()
            .put("userId", userId)
            .put("accessCode", "")
            .put("regionId", REGION_ID)
            .put("placeId", PLACE_ID)
            .put("clientId", CLIENT_ID)
            .put("loginDateTime", loginDateTime)
            .put("type", 5)
        call(session, "UserLogoutApi", body, userId)
    }

    private fun call(
        session: NetworkSession,
        api: String,
        body: JSONObject,
        userId: Long,
        baseUrl: String = session.titleBaseUrl,
    ): JSONObject {
        session.waitTurn()
        val endpoint = md5Lower(api + API_SUFFIX + OBFUSCATE_PARAM)
        val payload = encrypt(body.toString())
        val builder = Request.Builder()
            .url(baseUrl + endpoint)
            .header("Content-Type", "application/json")
            .header("charset", "UTF-8")
            .header("Mai-Encoding", MAI_ENCODING)
            .header("Content-Encoding", "deflate")
            // 必须显式置空，否则服务端可能返回空响应。
            .header("Accept-Encoding", "")
            .header("Expect", "100-continue")
            .header("number", "0")
            .header("User-Agent", "$endpoint#${if (userId > 0) userId else CLIENT_ID}")
            .post(payload.toRequestBody(null))

        val response = session.execute(builder.build())
        response.use {
            val bytes = it.body?.bytes() ?: ByteArray(0)
            if (!it.isSuccessful) {
                val hint = when (it.code) {
                    500 -> "（协议字段或加密版本不匹配；请稍后重新生成二维码再试）"
                    else -> ""
                }
                throw IllegalStateException("官方接口 $api 返回 HTTP ${it.code}$hint")
            }
            if (bytes.isEmpty()) {
                throw IllegalStateException("官方接口 $api 返回空响应，登录状态可能已失效")
            }
            val plain = try {
                decrypt(bytes)
            } catch (_: Exception) {
                throw IllegalStateException("官方接口 $api 响应解析失败")
            }
            return runCatching { JSONObject(plain) }
                .getOrElse { throw IllegalStateException("官方接口 $api 返回了无法识别的数据") }
        }
    }

    // ------------------------------------------------------------------
    // 映射到本地
    // ------------------------------------------------------------------

    private fun buildImport(
        user: JSONObject,
        details: List<JSONObject>,
        songs: List<Song>,
    ): OfficialImport {
        val songById = songs.associateBy { it.id }
        val byKey = LinkedHashMap<String, ScoreRow>()

        for (detail in details) {
            val musicId = detail.optInt("musicId", 0)
            if (musicId <= 0 || musicId >= 100000) continue
            val level = detail.optInt("level", -1)
            if (level !in 0..4) continue
            val baseId = musicId % 10000
            if (baseId <= 0) continue

            val playCount = detail.optInt("playCount", 0)
            val achievements = detail.optDouble("achievement", 0.0) / 10000.0
            if (playCount <= 0 && achievements <= 0.0) continue

            val chartType = if (musicId >= 10000) ChartType.DX else ChartType.SD
            // 官方记录可能仍保留已下架曲目的历史成绩，本地曲库无对应谱面时跳过。
            val chart = songById[baseId]?.chart(chartType, level) ?: continue
            val key = scoreKey(baseId, chartType, level)
            byKey[key] = ScoreRow(
                key = key,
                songId = baseId,
                chartType = chartType,
                levelIndex = level,
                achievements = achievements,
                dxRating = calcChartRating(chart.ds, achievements),
                dxScore = detail.optInt("deluxscoreMax", 0),
                rate = getCoefficient(achievements).rank,
                fc = COMBO_NAMES.getOrNull(detail.optInt("comboStatus", 0)),
                fs = SYNC_NAMES.getOrNull(detail.optInt("syncStatus", 0)),
                playCount = playCount,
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

        val b35Sum = b35.sumOf { it.displayRating() }
        val b15Sum = b15.sumOf { it.displayRating() }
        val b35Floor = if (b35.size >= 35) b35[34].dxRating else b35.lastOrNull()?.dxRating ?: 0
        val b15Floor = if (b15.size >= 15) b15[14].dxRating else b15.lastOrNull()?.dxRating ?: 0
        val rating = user.optInt("playerRating", 0).takeIf { it > 0 } ?: (b35Sum + b15Sum)
        val name = user.optString("userName").ifBlank { "舞萌玩家" }

        return OfficialImport(
            prober = ProberRow(
                provider = "official",
                playerName = name,
                nickname = name,
                rating = rating,
                b35Floor = b35Floor,
                b15Floor = b15Floor,
                b35Sum = b35Sum,
                b15Sum = b15Sum,
                updatedAt = nowIso(),
                iconId = user.optIntOrNull("iconId"),
                plateId = user.optIntOrNull("plateId"),
                frameId = user.optIntOrNull("frameId"),
                courseRank = user.optIntOrNull("courseRank"),
                classRank = user.optIntOrNull("classRank"),
                trophyName = null,
                trophyColor = null,
                star = user.optIntOrNull("totalAwake"),
            ),
            scores = promoted.values.toList(),
        )
    }

    // ------------------------------------------------------------------
    // 加解密 / 压缩 / 哈希
    // ------------------------------------------------------------------

    private fun encrypt(json: String): ByteArray {
        val compressed = deflate(json.toByteArray(Charsets.UTF_8))
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(AES_KEY, "AES"), IvParameterSpec(AES_IV))
        return cipher.doFinal(compressed)
    }

    private fun decrypt(bytes: ByteArray): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(AES_KEY, "AES"), IvParameterSpec(AES_IV))
        val compressed = cipher.doFinal(bytes)
        return String(inflate(compressed), Charsets.UTF_8)
    }

    /** JSON -> 原始 deflate -> 0x78 0x9C + Adler32 大端。 */
    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buffer)
            if (count <= 0) break
            out.write(buffer, 0, count)
        }
        deflater.end()
        val compressed = out.toByteArray()
        val adler = Adler32().apply { update(data) }.value
        return ByteArrayOutputStream(compressed.size + 6).apply {
            write(0x78)
            write(0x9C)
            write(compressed)
            write(((adler ushr 24) and 0xFF).toInt())
            write(((adler ushr 16) and 0xFF).toInt())
            write(((adler ushr 8) and 0xFF).toInt())
            write((adler and 0xFF).toInt())
        }.toByteArray()
    }

    /** 去掉 2 字节 zlib 头与 4 字节 Adler32，再解原始 deflate。 */
    private fun inflate(data: ByteArray): ByteArray {
        if (data.size < 6) return ByteArray(0)
        val inflater = Inflater(true)
        inflater.setInput(data, 2, data.size - 6)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!inflater.finished()) {
            val count = inflater.inflate(buffer)
            if (count > 0) {
                out.write(buffer, 0, count)
            } else if (inflater.needsInput() || inflater.needsDictionary()) {
                break
            } else {
                break
            }
        }
        inflater.end()
        return out.toByteArray()
    }

    private fun md5Lower(value: String): String = digestHex("MD5", value, upper = false)

    private fun sha256Upper(value: String): String = digestHex("SHA-256", value, upper = true)

    private fun digestHex(algorithm: String, value: String, upper: Boolean): String {
        val bytes = MessageDigest.getInstance(algorithm).digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { byte ->
            val hex = (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
            if (upper) hex.uppercase(Locale.ROOT) else hex
        }
    }

    // ------------------------------------------------------------------
    // HTTP
    // ------------------------------------------------------------------

    private class MemoryCookieJar : CookieJar {
        private val cookies = mutableListOf<Cookie>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            this.cookies.removeAll { old -> cookies.any { it.name == old.name && it.domain == old.domain } }
            this.cookies.addAll(cookies)
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> = cookies.filter { it.matches(url) }
    }

    private class NetworkSession {
        private val cookieJar = MemoryCookieJar()

        private val secureClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .cookieJar(cookieJar)
            .build()

        private val insecureClient: OkHttpClient by lazy {
            val trustAll = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val context = SSLContext.getInstance("TLS")
            context.init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(35, TimeUnit.SECONDS)
                .writeTimeout(35, TimeUnit.SECONDS)
                .cookieJar(cookieJar)
                .sslSocketFactory(context.socketFactory, trustAll)
                .hostnameVerifier { _, _ -> true }
                .build()
        }

        private var client = secureClient

        /** 标题服务器实际接口前缀，由 GetGameSettingApi 解析。 */
        var titleBaseUrl: String = BASE_URL + DEFAULT_RUNTIME_PATH

        private var lastCallAt: Long = 0L

        /** 按服务端要求节流；连发请求会被丢弃并返回空响应。 */
        fun waitTurn() {
            val wait = REQUEST_INTERVAL_MS - (System.currentTimeMillis() - lastCallAt)
            if (lastCallAt > 0L && wait > 0L) {
                try {
                    Thread.sleep(wait)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
            lastCallAt = System.currentTimeMillis()
        }

        fun execute(request: Request): Response {
            return try {
                client.newCall(request).execute()
            } catch (error: SSLException) {
                if (client === insecureClient) throw error
                // 官方游戏网关在部分网络下证书链不完整；仅对这条链路回退。
                client = insecureClient
                insecureClient.newCall(request).execute()
            }
        }

        fun close() {
            secureClient.connectionPool.evictAll()
            secureClient.dispatcher.executorService.shutdown()
            if (client === insecureClient) {
                insecureClient.connectionPool.evictAll()
                insecureClient.dispatcher.executorService.shutdown()
            }
        }
    }
}
