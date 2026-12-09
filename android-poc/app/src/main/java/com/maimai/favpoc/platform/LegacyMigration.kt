package com.maimai.favpoc.platform

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * One-time, best-effort export from the old WebView build.
 *
 * The 0.2.x app stored everything in IndexedDB under
 * https://appassets.androidplatform.net. This hidden WebView opens the same
 * origin, reads the Dexie object stores through the raw IndexedDB API, and
 * hands the data to the native database before the Compose app boots.
 *
 * It never touches the network and is destroyed immediately after the read.
 */
object LegacyMigration {
    private const val MIGRATE_URL = "https://appassets.androidplatform.net/assets/migrate.html"
    private const val TIMEOUT_MS = 8_000L

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun export(context: Context): JSONObject? = withContext(Dispatchers.Main) {
        val result = CompletableDeferred<String?>()
        val web = try {
            WebView(context)
        } catch (_: Exception) {
            return@withContext null
        }
        try {
            web.settings.javaScriptEnabled = true
            web.settings.domStorageEnabled = true
            web.settings.databaseEnabled = true
            web.settings.allowFileAccess = false
            web.settings.allowContentAccess = false
            web.settings.cacheMode = WebSettings.LOAD_NO_CACHE
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    if (request?.url?.toString() != MIGRATE_URL) return null
                    return try {
                        WebResourceResponse(
                            "text/html",
                            "utf-8",
                            context.assets.open("migrate.html"),
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            val bridge = object {
                @JavascriptInterface
                fun deliver(raw: String) {
                    result.complete(raw)
                }
            }
            web.addJavascriptInterface(bridge, "MaiMateMigration")
            web.loadUrl(MIGRATE_URL)

            val raw = withTimeoutOrNull(TIMEOUT_MS) { result.await() }
            if (raw.isNullOrBlank()) null else try {
                JSONObject(raw)
            } catch (_: Exception) {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            try {
                web.removeJavascriptInterface("MaiMateMigration")
            } catch (_: Exception) {
            }
            try {
                web.stopLoading()
            } catch (_: Exception) {
            }
            try {
                web.destroy()
            } catch (_: Exception) {
            }
        }
    }
}
