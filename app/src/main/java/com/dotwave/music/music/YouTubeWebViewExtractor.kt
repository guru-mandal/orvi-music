package com.dotwave.music.music

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Fallback YouTube stream extractor using Android's real Chromium WebView.
 * When raw InnerTube/NewPipe requests are blocked with LOGIN_REQUIRED on mobile carrier IPs,
 * loading m.youtube.com/watch?v=... inside WebView generates genuine BotGuard poTokens (pot=)
 * and mints playable googlevideo.com/videoplayback URLs for ExoPlayer.
 */
object YouTubeWebViewExtractor {

    private const val TAG = "OrviVideo"

    @SuppressLint("SetJavaScriptEnabled")
    fun extractVideoStreams(
        context: Context,
        videoId: String,
        timeoutMs: Long = 9000L
    ): List<YouTubeNewPipeSource.VideoQualityOption> {
        if (videoId.isBlank()) return emptyList()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Log.w(TAG, "WebViewExtractor called on main thread, skipping")
            return emptyList()
        }

        val app = context.applicationContext
        val mainHandler = Handler(Looper.getMainLooper())
        val latch = CountDownLatch(1)

                class CaptureState {
                    @Volatile var videoUrl = ""
                    @Volatile var audioUrl = ""
                    @Volatile var height = 0
                    @Volatile var muxed = false
                    @Volatile var webViewRef: WebView? = null
                    @Volatile var countdownScheduled = false
                    val optionsMap = LinkedHashMap<Int, YouTubeNewPipeSource.VideoQualityOption>()
                }
        val state = CaptureState()

        val finishRunnable = Runnable {
            latch.countDown()
        }

        mainHandler.post {
            try {
                val wv = WebView(app)
                state.webViewRef = wv
                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    loadsImagesAutomatically = false
                    blockNetworkImage = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                }
                YouTubeNewPipeSource.webViewUserAgent = wv.settings.userAgentString.orEmpty()
                runCatching {
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    cm.setAcceptThirdPartyCookies(wv, true)
                }

                wv.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val u = request?.url?.toString().orEmpty()
                        if ((u.contains("manifest.googlevideo.com", true) || u.contains("hls_variant", true)) && u.contains(".m3u8", true)) {
                            if (state.videoUrl.isBlank()) {
                                state.videoUrl = u
                                state.muxed = true
                                state.height = 720
                                Log.d(TAG, "WebViewExtractor($videoId) captured HLS manifest")
                                mainHandler.removeCallbacks(finishRunnable)
                                latch.countDown()
                            }
                        } else if (u.contains("googlevideo.com/videoplayback", ignoreCase = true)) {
                            val parsed = runCatching { Uri.parse(u) }.getOrNull()
                            val isUmp = parsed?.getQueryParameter("ump") == "1" || parsed?.getQueryParameter("sabr") == "1"
                            if (isUmp) {
                                return super.shouldInterceptRequest(view, request)
                            }
                            val cleanUrl = sanitizePlaybackUrl(u)
                            val mime = parsed?.getQueryParameter("mime").orEmpty().lowercase()
                            val itag = parsed?.getQueryParameter("itag").orEmpty()

                            if (mime.contains("video") || itag in setOf("18", "22", "134", "135", "136", "137", "243", "244", "247", "248", "396", "397", "398", "399")) {
                                val h = when (itag) {
                                    "137", "248", "399" -> 1080
                                    "136", "247", "398", "22" -> 720
                                    "135", "244", "397" -> 480
                                    "134", "243", "396", "18" -> 360
                                    else -> 720
                                }
                                val isMux = itag == "18" || itag == "22"
                                synchronized(state.optionsMap) {
                                    state.optionsMap[h] = YouTubeNewPipeSource.VideoQualityOption(
                                        height = h,
                                        label = if (isMux) "${h}p" else "${h}p HD",
                                        videoUrl = cleanUrl,
                                        audioUrl = if (isMux) "" else state.audioUrl,
                                        isMuxed = isMux || state.audioUrl.isBlank()
                                    )
                                }
                                if (state.videoUrl.isBlank() || h > state.height) {
                                    state.videoUrl = cleanUrl
                                    state.muxed = isMux
                                    state.height = h
                                    Log.d(TAG, "WebViewExtractor($videoId) captured VIDEO itag=$itag h=$h muxed=$isMux")
                                    if (h >= 720 && (state.muxed || state.audioUrl.isNotBlank())) {
                                        mainHandler.removeCallbacks(finishRunnable)
                                        latch.countDown()
                                    } else if (!state.countdownScheduled) {
                                        state.countdownScheduled = true
                                        mainHandler.postDelayed(finishRunnable, 1600L)
                                    }
                                }
                            } else if (mime.contains("audio") || itag in setOf("139", "140", "141", "249", "250", "251")) {
                                if (state.audioUrl.isBlank()) {
                                    state.audioUrl = cleanUrl
                                    Log.d(TAG, "WebViewExtractor($videoId) captured AUDIO itag=$itag")
                                    if (state.height >= 720 && state.videoUrl.isNotBlank()) {
                                        mainHandler.removeCallbacks(finishRunnable)
                                        latch.countDown()
                                    }
                                }
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        view?.evaluateJavascript(
                            """
                            try {
                              var exp = Date.now() + 2592000000;
                              localStorage.setItem('yt-player-quality', JSON.stringify({data:'hd1080', creation: Date.now(), expiration: exp}));
                            } catch(e){}
                            """.trimIndent(),
                            null
                        )
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.evaluateJavascript(
                            """
                            (function(){
                              try {
                                var v = document.querySelector('video');
                                if (v) { v.muted = true; v.play().catch(function(){}); }
                                var b = document.querySelector('.ytp-large-play-button, button[aria-label*="Play"]');
                                if (b) b.click();
                              } catch(e){}
                            })();
                            """.trimIndent(),
                            null
                        )
                    }
                }

                wv.loadUrl(
                    "https://m.youtube.com/watch?v=$videoId",
                    mapOf("Referer" to "https://m.youtube.com/")
                )
            } catch (e: Exception) {
                Log.e(TAG, "WebViewExtractor($videoId) init failed: ${e.message}")
                latch.countDown()
            }
        }

        runCatching { latch.await(timeoutMs, TimeUnit.MILLISECONDS) }

        mainHandler.post {
            runCatching {
                mainHandler.removeCallbacks(finishRunnable)
                state.webViewRef?.stopLoading()
                state.webViewRef?.loadUrl("about:blank")
                state.webViewRef?.destroy()
                state.webViewRef = null
            }
        }

        if (state.videoUrl.isBlank()) {
            Log.d(TAG, "WebViewExtractor($videoId) timed out with no video URL")
            return emptyList()
        }

        val collected = synchronized(state.optionsMap) {
            state.optionsMap.values.map { opt ->
                if (!opt.isMuxed && opt.audioUrl.isBlank() && state.audioUrl.isNotBlank()) {
                    opt.copy(audioUrl = state.audioUrl, isMuxed = false)
                } else {
                    opt
                }
            }.sortedByDescending { it.height }
        }
        if (collected.isNotEmpty()) return collected
        val hFinal = if (state.height > 0) state.height else 720
        val label = if (state.muxed) "${hFinal}p" else "${hFinal}p HD"
        return listOf(
            YouTubeNewPipeSource.VideoQualityOption(
                height = hFinal,
                label = label,
                videoUrl = state.videoUrl,
                audioUrl = if (state.muxed) "" else state.audioUrl,
                isMuxed = state.muxed || state.audioUrl.isBlank()
            )
        )
    }

    private fun sanitizePlaybackUrl(rawUrl: String): String {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return rawUrl
        val sparams = uri.getQueryParameter("sparams").orEmpty().split(",").toSet()
        val dropKeys = setOf("range", "rn", "rbuf")
        val builder = uri.buildUpon().clearQuery()
        for (name in uri.queryParameterNames) {
            if (name in dropKeys && name !in sparams) continue
            for (value in uri.getQueryParameters(name)) {
                builder.appendQueryParameter(name, value)
            }
        }
        return builder.build().toString()
    }
}
