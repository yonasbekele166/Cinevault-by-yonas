package com.example.services

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.config.StreamProvider
import com.example.config.StreamProviders
import com.example.models.CapturedStreamInfo
import com.example.models.CapturedSubtitleTrack
import com.example.models.MediaType
import com.example.models.StreamQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import kotlin.coroutines.resume

/**
 * Utility + headless WebView sniffer that extracts playable .m3u8 / .mp4 stream URLs
 * and their required Referer / Origin / User-Agent headers from VidLink, VidFast, VidCore, or CineSrc.
 */
object StreamSniffer {

    private val NON_VIDEO_EXTENSIONS = listOf(
        ".js", ".css", ".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg",
        ".woff", ".woff2", ".ttf", ".ico", ".json", ".vtt", ".srt", ".ass",
        ".ts", ".m4s", ".aac", ".key", ".html", ".php"
    )

    const val DEFAULT_BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val EXCLUDED_KEYWORDS = listOf(
        "doubleclick", "googlesyndication", "adsterra", "popads", "propeller",
        "exoclick", "analytics", "favicon", "thumbnail", "preview", "trailer",
        "bumper", "vast", "vpaid", "adserver", "pagead", "jwplayer.js"
    )

    fun isPlayableStreamUrl(url: String, acceptHeader: String? = null): Boolean {
        if (url.isBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") return false

        val lower = url.lowercase()
        val path = uri.path?.lowercase().orEmpty()

        if (EXCLUDED_KEYWORDS.any { lower.contains(it) }) return false
        if (NON_VIDEO_EXTENSIONS.any { path.endsWith(it) }) return false

        if (path.endsWith(".m3u8") || lower.contains(".m3u8?")) return true
        if (path.endsWith(".mp4") || lower.contains(".mp4?")) return true
        if (path.endsWith(".webm") || lower.contains(".webm?")) return true
        if (path.endsWith(".mkv") || lower.contains(".mkv?")) return true

        val acceptLower = acceptHeader?.lowercase().orEmpty()
        if (acceptLower.contains("application/vnd.apple.mpegurl") ||
            acceptLower.contains("application/x-mpegurl") ||
            acceptLower.contains("video/mp4")
        ) {
            return true
        }

        // Common embed CDN playlist URLs without explicit extension
        if ((lower.contains("/master.") || lower.contains("/playlist.") || lower.contains("type=m3u8")) &&
            !lower.contains(".json")
        ) {
            return true
        }

        return false
    }

    fun isSubtitleUrl(url: String, acceptHeader: String? = null): Boolean {
        if (url.isBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") return false

        val lower = url.lowercase()
        val path = uri.path?.lowercase().orEmpty()
        if (EXCLUDED_KEYWORDS.any { lower.contains(it) }) return false

        if (path.endsWith(".vtt") || lower.contains(".vtt?") || lower.contains("format=vtt")) return true
        if (path.endsWith(".srt") || lower.contains(".srt?") || lower.contains("format=srt")) return true

        val acceptLower = acceptHeader?.lowercase().orEmpty()
        if (acceptLower.contains("text/vtt") || acceptLower.contains("application/x-subrip")) {
            return true
        }
        return false
    }

    fun inferSubtitleLabelFromUrl(url: String): Pair<String, String> {
        val lower = url.lowercase()
        val langMap = listOf(
            "en" to "English",
            "eng" to "English",
            "es" to "Spanish",
            "spa" to "Spanish",
            "fr" to "French",
            "fre" to "French",
            "de" to "German",
            "ar" to "Arabic",
            "pt" to "Portuguese",
            "it" to "Italian",
            "ru" to "Russian",
            "ja" to "Japanese",
            "ko" to "Korean",
            "zh" to "Chinese",
            "hi" to "Hindi"
        )
        val matched = langMap.firstOrNull { (code, name) ->
            lower.contains("/$code.") ||
                lower.contains("_$code.") ||
                lower.contains("-$code.") ||
                lower.contains("lang=$code") ||
                lower.contains(name.lowercase())
        }
        return if (matched != null) {
            matched.first.take(2) to matched.second
        } else {
            "en" to "English (Stream)"
        }
    }

    fun scoreStreamCandidate(url: String): Int {
        val lower = url.lowercase()
        var score = 0
        if (lower.contains("master") || lower.contains("playlist") || lower.contains("index")) score += 40
        if (lower.contains(".mp4")) score += 35
        if (lower.contains(".m3u8")) score += 30
        if (lower.contains("1080") || lower.contains("720")) score += 10
        return score
    }

    val STREAM_PROBE_JS = """
        (function() {
          try {
            if (typeof CineVaultStreamBridge === 'undefined') return;
            function checkUrl(u) {
              if (!u || typeof u !== 'string') return;
              var low = u.toLowerCase();
              if (low.indexOf('http') === 0 && (low.indexOf('.m3u8') !== -1 || low.indexOf('.mp4') !== -1)) {
                CineVaultStreamBridge.onStreamDetected(u);
              } else if (low.indexOf('http') === 0 && (low.indexOf('.vtt') !== -1 || low.indexOf('.srt') !== -1)) {
                if (typeof CineVaultStreamBridge.onSubtitleDetected === 'function') {
                  CineVaultStreamBridge.onSubtitleDetected(u, '', '');
                }
              }
            }
            document.querySelectorAll('video, source').forEach(function(v) {
              checkUrl(v.currentSrc || v.src || (v.getAttribute && v.getAttribute('src')));
            });
            document.querySelectorAll('track').forEach(function(t) {
              var src = t.src || (t.getAttribute && t.getAttribute('src'));
              if (src && src.indexOf('http') === 0 && typeof CineVaultStreamBridge.onSubtitleDetected === 'function') {
                CineVaultStreamBridge.onSubtitleDetected(
                  src,
                  t.label || (t.getAttribute && t.getAttribute('label')) || '',
                  t.srclang || (t.getAttribute && t.getAttribute('srclang')) || ''
                );
              }
            });
            if (window.performance && typeof window.performance.getEntriesByType === 'function') {
              var entries = window.performance.getEntriesByType('resource') || [];
              for (var i = 0; i < entries.length; i++) {
                checkUrl(entries[i].name);
              }
            }
          } catch (e) {}
        })();
    """.trimIndent()

    suspend fun resolvePlayableStream(
        context: Context,
        mediaKey: String,
        mediaType: MediaType,
        tmdbId: Int,
        imdbId: String?,
        season: Int,
        episode: Int,
        preferredProviderId: String,
        targetQuality: StreamQuality,
        cachedStream: CapturedStreamInfo? = null,
        excludedProviderIds: Set<String> = emptySet()
    ): Result<CapturedStreamInfo> {
        if (cachedStream != null &&
            cachedStream.providerId !in excludedProviderIds &&
            isPlayableStreamUrl(cachedStream.url)
        ) {
            return Result.success(cachedStream)
        }

        val orderedProviders = buildList {
            val primary = StreamProviders.findById(preferredProviderId)
            if (primary.id !in excludedProviderIds) {
                add(primary)
            }
            StreamProviders.providers.forEach { provider ->
                if (provider.id != primary.id && provider.id !in excludedProviderIds) {
                    add(provider)
                }
            }
        }

        for (provider in orderedProviders) {
            val embedUrl = if (mediaType == MediaType.TV) {
                provider.buildTvUrl(
                    tmdbId = tmdbId,
                    imdbId = imdbId,
                    season = season.coerceAtLeast(1),
                    episode = episode.coerceAtLeast(1),
                    quality = targetQuality
                )
            } else {
                provider.buildMovieUrl(
                    tmdbId = tmdbId,
                    imdbId = imdbId,
                    quality = targetQuality
                )
            }

            val captured = withTimeoutOrNull(14_000L) {
                sniffSingleProvider(
                    context = context.applicationContext,
                    mediaKey = mediaKey,
                    provider = provider,
                    embedUrl = embedUrl
                )
            }
            if (captured != null) {
                return Result.success(captured)
            }
        }

        return Result.failure(
            IllegalStateException(
                "Could not capture downloadable video stream from VidLink, VidFast, VidCore, or CineSrc. Play the video briefly first, then tap Download."
            )
        )
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private suspend fun sniffSingleProvider(
        context: Context,
        mediaKey: String,
        provider: StreamProvider,
        embedUrl: String
    ): CapturedStreamInfo? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val adBlocker = AdBlockerEngine()
            val mainHandler = Handler(Looper.getMainLooper())
            var webView: WebView? = null
            var finished = false
            var bestCandidate: CapturedStreamInfo? = null
            val capturedSubs = Collections.synchronizedList(mutableListOf<CapturedSubtitleTrack>())

            fun finishWith(result: CapturedStreamInfo?) {
                if (finished) return
                finished = true
                mainHandler.removeCallbacksAndMessages(null)
                runCatching {
                    webView?.stopLoading()
                    webView?.destroy()
                }
                webView = null
                val enriched = result?.copy(
                    capturedSubtitles = capturedSubs.distinctBy { it.url }
                )
                if (cont.isActive) {
                    cont.resume(enriched)
                }
            }

            val probeRunnable = object : Runnable {
                override fun run() {
                    if (finished) return
                    webView?.evaluateJavascript(STREAM_PROBE_JS, null)
                    mainHandler.postDelayed(this, 1400L)
                }
            }

            try {
                val wv = WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.setSupportMultipleWindows(true)
                    settings.javaScriptCanOpenWindowsAutomatically = false

                    val ua = settings.userAgentString?.takeIf { it.isNotBlank() }
                        ?: DEFAULT_BROWSER_USER_AGENT
                    val embedUri = runCatching { Uri.parse(embedUrl) }.getOrNull()
                    val defaultOrigin = if (embedUri?.scheme != null && embedUri.host != null) {
                        "${embedUri.scheme}://${embedUri.host}"
                    } else {
                        "https://${provider.primaryDomain}"
                    }

                    fun headerIgnoreCase(headers: Map<String, String>, name: String): String? =
                        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }
                            ?.value
                            ?.takeIf { it.isNotBlank() }

                    fun buildStreamHeaders(requestHeaders: Map<String, String>): Map<String, String> = buildMap {
                        put("User-Agent", headerIgnoreCase(requestHeaders, "User-Agent") ?: ua)
                        put("Referer", headerIgnoreCase(requestHeaders, "Referer") ?: embedUrl)
                        put("Origin", headerIgnoreCase(requestHeaders, "Origin") ?: defaultOrigin)
                    }

                    fun recordSubtitleCandidate(
                        url: String,
                        label: String,
                        lang: String,
                        requestHeaders: Map<String, String>
                    ) {
                        if (!isSubtitleUrl(url, headerIgnoreCase(requestHeaders, "Accept"))) return
                        val (inferredLang, inferredLabel) = inferSubtitleLabelFromUrl(url)
                        val resolvedLang = lang.trim().lowercase().ifBlank { inferredLang }
                        val resolvedLabel = label.trim().ifBlank {
                            if (lang.isNotBlank()) SubtitleFetcher.languageNameFor(lang) else inferredLabel
                        }
                        val mergedHeaders = buildStreamHeaders(requestHeaders)
                        synchronized(capturedSubs) {
                            if (capturedSubs.none { it.url == url }) {
                                capturedSubs.add(
                                    CapturedSubtitleTrack(
                                        mediaKey = mediaKey,
                                        providerId = provider.id,
                                        url = url,
                                        label = resolvedLabel,
                                        language = resolvedLang,
                                        headers = mergedHeaders
                                    )
                                )
                            }
                        }
                    }

                    fun recordCandidate(url: String, requestHeaders: Map<String, String>) {
                        val acceptHeader = headerIgnoreCase(requestHeaders, "Accept")
                        if (isSubtitleUrl(url, acceptHeader)) {
                            recordSubtitleCandidate(url, "", "", requestHeaders)
                            return
                        }
                        if (!isPlayableStreamUrl(url, acceptHeader)) return
                        val mergedHeaders = buildStreamHeaders(requestHeaders)
                        val candidate = CapturedStreamInfo(
                            mediaKey = mediaKey,
                            providerId = provider.id,
                            url = url,
                            headers = mergedHeaders,
                            isHls = url.contains(".m3u8", ignoreCase = true)
                        )
                        val score = scoreStreamCandidate(url)
                        val currentBestScore = bestCandidate?.let { scoreStreamCandidate(it.url) } ?: -1
                        if (score > currentBestScore) {
                            bestCandidate = candidate
                            // Brief settle window so sibling <track> subtitle requests can also be captured
                            val delayMs = if (score >= 35) 950L else 1900L
                            mainHandler.postDelayed({ finishWith(bestCandidate) }, delayMs)
                        }
                    }

                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onStreamDetected(url: String) {
                                recordCandidate(url, emptyMap())
                            }

                            @JavascriptInterface
                            fun onSubtitleDetected(url: String, label: String, lang: String) {
                                recordSubtitleCandidate(url, label, lang, emptyMap())
                            }
                        },
                        "CineVaultStreamBridge"
                    )

                    webChromeClient = object : WebChromeClient() {
                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: Message?
                        ): Boolean = false
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (adBlocker.shouldBlockResource(reqUrl, provider, enabled = true)) {
                                return adBlocker.emptyBlockedResponse()
                            }
                            recordCandidate(reqUrl, request?.requestHeaders.orEmpty())
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val target = request?.url?.toString().orEmpty()
                            return adBlocker.shouldBlockNavigation(target, provider, enabled = true)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            view?.evaluateJavascript(AdBlockerEngine.AD_CLEANUP_JS, null)
                            view?.evaluateJavascript(STREAM_PROBE_JS, null)
                        }
                    }
                }

                webView = wv
                wv.loadUrl(embedUrl)
                mainHandler.postDelayed(probeRunnable, 1500L)
            } catch (_: Throwable) {
                finishWith(null)
            }

            cont.invokeOnCancellation {
                mainHandler.post { finishWith(null) }
            }
        }
    }
}
