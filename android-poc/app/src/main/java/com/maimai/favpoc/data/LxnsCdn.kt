package com.maimai.favpoc.data

import okhttp3.Interceptor
import okhttp3.Response

/**
 * 落雪游戏资源有两个可用域名：
 *
 * - `assets2.lxns.net`：API 文档里的源站（腾讯 COS）。部分移动网络下单个全量 GET 会被
 *   严重限速，头像/姓名框/曲绘经常要等几十秒甚至几分钟才出来。
 * - `assets.lxns.net`：同一份资源的 EdgeOne CDN 域名，实测稳定且快得多。
 *
 * 图片请求先走 CDN，失败再回源站，避免官方扫码同步后头像长时间空白。只改图片路径，
 * 不动 `/music` 等由 ChartPreviewCache 自己用 Range 分片处理的资源。
 */
object LxnsCdn {
    const val FAST_HOST = "assets.lxns.net"
    const val ORIGIN_HOST = "assets2.lxns.net"

    // 边框（frame）只在源站存在，快域名会返回 404，因此不做故障切换。
    private val IMAGE_PREFIXES = listOf(
        "/maimai/icon/",
        "/maimai/plate/",
        "/maimai/jacket/",
    )

    private fun shouldFailover(host: String, encodedPath: String): Boolean =
        host == ORIGIN_HOST && IMAGE_PREFIXES.any { encodedPath.startsWith(it) }

    fun failoverInterceptor(): Interceptor = Interceptor { chain ->
        val request = chain.request()
        if (!shouldFailover(request.url.host, request.url.encodedPath)) {
            return@Interceptor chain.proceed(request)
        }

        val fastRequest = request.newBuilder()
            .url(request.url.newBuilder().host(FAST_HOST).build())
            .build()
        val fastResponse: Response? = try {
            chain.proceed(fastRequest)
        } catch (_: Exception) {
            null
        }
        if (fastResponse != null && fastResponse.isSuccessful) {
            fastResponse
        } else {
            fastResponse?.close()
            chain.proceed(request)
        }
    }
}
