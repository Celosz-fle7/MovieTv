package com.nobuzero.stream.data

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

data class ExtractedStream(
    val url: String,
    val mimeType: String?,
    val headers: Map<String, String>
)

/**
 * Headless WebView network sniffer that resolves HTML embed players (AutoEmbed, VidSrc, SmashyStream, etc.)
 * into real playable `.m3u8` / `.mp4` / `.mpd` stream URLs + exact Referer/Origin/User-Agent headers
 * for Media3 ExoPlayer. Runs one offscreen WebView at a time so 1 GB RAM TV boxes stay OOM-safe.
 */
class WebViewStreamExtractor(private val context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    suspend fun extractFromCandidates(
        candidates: List<String>,
        timeoutPerCandidateMs: Long = 7_500L
    ): ExtractedStream? {
        for (embedUrl in candidates) {
            if (isDirectMediaUrl(embedUrl)) {
                return ExtractedStream(
                    url = embedUrl,
                    mimeType = inferMimeType(embedUrl),
                    headers = mapOf("User-Agent" to MOBILE_CHROME_UA)
                )
            }
            val result = withTimeoutOrNull(timeoutPerCandidateMs) {
                extractSingle(embedUrl)
            }
            if (result != null) return result
        }
        return null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun extractSingle(embedUrl: String): ExtractedStream? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val finished = AtomicBoolean(false)
            val webView = WebView(appContext)
            val embedOrigin = extractOrigin(embedUrl)

            fun finishWith(result: ExtractedStream?) {
                if (finished.compareAndSet(false, true)) {
                    mainHandler.removeCallbacksAndMessages(webView)
                    runCatching {
                        webView.stopLoading()
                        webView.loadUrl("about:blank")
                        webView.destroy()
                    }
                    if (cont.isActive) cont.resume(result)
                }
            }

            cont.invokeOnCancellation {
                mainHandler.post { finishWith(null) }
            }

            webView.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                useWideViewPort = true
                loadWithOverviewMode = true
                userAgentString = MOBILE_CHROME_UA
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
            }

            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

            webView.webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?
                ): Boolean = false
            }

            webView.webViewClient = object : WebViewClient() {
                @Suppress("OVERRIDE_DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                    val target = url.orEmpty()
                    if (!target.startsWith("http")) return true
                    return isAdOrTracker(target)
                }

                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val reqUrl = request?.url?.toString() ?: return null
                    if (isAdOrTracker(reqUrl)) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    if (!finished.get() && isPlayableStreamRequest(reqUrl)) {
                        val reqHeaders = buildMap {
                            request.requestHeaders?.forEach { (k, v) ->
                                if (!k.isNullOrBlank() && !v.isNullOrBlank()) put(k, v)
                            }
                            if (!containsKey("User-Agent") && !containsKey("user-agent")) {
                                put("User-Agent", MOBILE_CHROME_UA)
                            }
                            if (!containsKey("Referer") && !containsKey("referer") && embedOrigin != null) {
                                put("Referer", "$embedOrigin/")
                            }
                            if (!containsKey("Origin") && !containsKey("origin") && embedOrigin != null) {
                                put("Origin", embedOrigin)
                            }
                            val cookies = runCatching { CookieManager.getInstance().getCookie(reqUrl) }.getOrNull()
                            if (!cookies.isNullOrBlank() && !containsKey("Cookie")) {
                                put("Cookie", cookies)
                            }
                        }
                        val extracted = ExtractedStream(
                            url = reqUrl,
                            mimeType = inferMimeType(reqUrl),
                            headers = reqHeaders
                        )
                        mainHandler.post { finishWith(extracted) }
                    }
                    return null
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (finished.get()) return
                    val clickJs = """
                        (function(){
                          var sel = 'video, button[aria-label*="play" i], .play-btn, .play-button, .vjs-big-play-button, .plyr__control--overlaid, .art-icon-play, #play';
                          var el = document.querySelector(sel);
                          if (el) { try { el.click(); } catch(e){} }
                          document.querySelectorAll('iframe').forEach(function(f){
                            try {
                              var doc = f.contentDocument || f.contentWindow.document;
                              var inner = doc && doc.querySelector(sel);
                              if (inner) inner.click();
                            } catch(e){}
                          });
                        })();
                    """.trimIndent()
                    listOf(250L, 1_100L, 2_400L).forEach { delayMs ->
                        mainHandler.postDelayed({
                            if (!finished.get()) {
                                runCatching { view?.evaluateJavascript(clickJs, null) }
                            }
                        }, delayMs)
                    }
                }
            }

            val initialHeaders = buildMap {
                if (embedOrigin != null) put("Referer", "$embedOrigin/")
            }
            webView.loadUrl(embedUrl, initialHeaders)
        }
    }

    private fun extractOrigin(url: String): String? = runCatching {
        val u = Uri.parse(url)
        val scheme = u.scheme ?: return@runCatching null
        val host = u.host ?: return@runCatching null
        "$scheme://$host"
    }.getOrNull()

    private fun isDirectMediaUrl(url: String): Boolean {
        val clean = url.substringBefore('?').lowercase(Locale.ROOT)
        return clean.endsWith(".m3u8") ||
            clean.endsWith(".mpd") ||
            clean.endsWith(".mp4") ||
            clean.endsWith(".mkv") ||
            clean.endsWith(".webm")
    }

    private fun isPlayableStreamRequest(url: String): Boolean {
        if (!url.startsWith("http")) return false
        val lower = url.lowercase(Locale.ROOT)
        val clean = lower.substringBefore('?')
        if (IGNORED_EXTENSIONS.any { clean.endsWith(it) }) return false
        if (isAdOrTracker(lower)) return false

        return clean.endsWith(".m3u8") ||
            clean.endsWith(".mpd") ||
            clean.endsWith(".mp4") ||
            clean.endsWith(".mkv") ||
            clean.endsWith(".webm") ||
            clean.endsWith("/master.txt") ||
            clean.endsWith("/index.txt") ||
            clean.endsWith("/playlist.txt") ||
            lower.contains(".m3u8?") ||
            lower.contains("/master.m3u8") ||
            lower.contains("/playlist.m3u8")
    }

    private fun inferMimeType(url: String): String? {
        val lower = url.lowercase(Locale.ROOT)
        val clean = lower.substringBefore('?')
        return when {
            clean.endsWith(".m3u8") || lower.contains(".m3u8?") || clean.endsWith("/master.txt") || clean.endsWith("/index.txt") ->
                "application/x-mpegURL"
            clean.endsWith(".mpd") || lower.contains(".mpd?") -> "application/dash+xml"
            clean.endsWith(".mp4") || lower.contains(".mp4?") -> "video/mp4"
            clean.endsWith(".mkv") -> "video/x-matroska"
            clean.endsWith(".webm") -> "video/webm"
            else -> null
        }
    }

    private fun isAdOrTracker(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return AD_HOST_MARKERS.any { lower.contains(it) }
    }

    companion object {
        private const val MOBILE_CHROME_UA =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        private val IGNORED_EXTENSIONS = listOf(
            ".js", ".css", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg",
            ".woff", ".woff2", ".ttf", ".ico", ".vtt", ".srt", ".ass", ".ts", ".m4s"
        )

        private val AD_HOST_MARKERS = listOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googletagmanager.com",
            "google-analytics.com",
            "histats.com",
            "createlouisville.org",
            "tagivi.com",
            "popads.net",
            "cloudflareinsights.com",
            "adservice.google",
            "/ad_beacon.php",
            "disable-devtool"
        )
    }
}
