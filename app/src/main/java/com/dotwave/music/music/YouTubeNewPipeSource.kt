package com.dotwave.music.music

import android.content.Context
import com.dotwave.music.utils.NetClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object YouTubeNewPipeSource {

    private const val YT_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

    private const val ANDROID_UA =
        "com.google.android.youtube/20.10.38 (Linux; U; Android 14; en_US) gzip"

    private const val VISIONOS_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"

    private const val ANDROID_VR_UA =
        "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

    private const val CACHE_TTL_MS = 45 * 60 * 1000L

    data class ResolvedYouTubeAudio(
        val highUrl: String,
        val medUrl: String,
        val lowUrl: String,
        val highBitrate: Int,
        val suffix: String,
        val ts: Long
    )

    data class VideoQualityOption(
        val height: Int,
        val label: String,
        val videoUrl: String,
        val audioUrl: String = "",
        val isMuxed: Boolean = false
    )

    private val resolvedCache = ConcurrentHashMap<String, ResolvedYouTubeAudio>()
    private val inFlightAudioLocks = ConcurrentHashMap<String, Any>()
    private val videoCache = ConcurrentHashMap<String, Pair<Long, List<VideoQualityOption>>>()

    @Volatile
    private var cachedVisitorData: String = ""
    @Volatile
    private var visitorTs: Long = 0L
    @Volatile
    private var initialized = false
    @Volatile
    var appContext: Context? = null
        private set
    @Volatile
    var webViewUserAgent: String = ""

    private fun logD(msg: String) {
        try {
            android.util.Log.d("OrviVideo", msg)
        } catch (_: Throwable) {
        }
    }

    private fun logE(msg: String, err: Throwable? = null) {
        try {
            android.util.Log.e("OrviVideo", msg, err)
        } catch (_: Throwable) {
        }
    }

    fun initContext(context: Context) {
        appContext = context.applicationContext
    }

    fun ensureInit() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            NewPipe.init(
                OkHttpNpDownloader,
                Localization("en", "IN"),
                ContentCountry("IN")
            )
            initialized = true
        }
    }

    fun warmUp() {
        ensureInit()
        getVisitorData()
    }

    fun invalidateCache(youtubeUrl: String) {
        val clean = youtubeUrl.trim()
        resolvedCache.remove(clean)
        videoCache.remove(clean)
    }

    fun searchMusicVideos(query: String, limit: Int = 14): List<MusicTrack> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        ensureInit()
        val items = runCatching {
            val ext = ServiceList.YouTube.getSearchExtractor(
                "$q official music video",
                listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
                ""
            )
            ext.fetchPage()
            ext.initialPage.items.filterIsInstance<StreamInfoItem>()
        }.getOrNull().orEmpty()
        val mapped = items.asSequence()
            .filter { !it.isShortFormContent && it.duration in 45..1800 }
            .distinctBy { it.url }
            .take(limit)
            .map { item ->
                val vid = extractVideoId(item.url)
                val thumb = item.thumbnails
                    .maxByOrNull { it.width * it.height }
                    ?.url
                    ?.takeIf { it.isNotBlank() }
                    ?: if (vid.isNotBlank()) "https://i.ytimg.com/vi/$vid/hqdefault.jpg" else ""
                MusicTrack(
                    id = if (vid.isNotBlank()) "yt_$vid" else "yt_${item.url.hashCode()}",
                    title = item.name.orEmpty().trim().ifBlank { "Music Video" },
                    artist = item.uploaderName.orEmpty().trim().ifBlank { "YouTube" },
                    album = "Music Video",
                    durationSec = item.duration.toInt().coerceAtLeast(0),
                    imageUrl = thumb,
                    youtubeUrl = item.url,
                    sourceTag = "YT VIDEO"
                )
            }.toList()
        return mapped.ifEmpty {
            searchVideosViaWebInnerTube("$q official music video", limit)
                .ifEmpty { searchViaInnerTube("$q official music video", limit) }
        }
    }

    private fun searchVideosViaWebInnerTube(query: String, limit: Int): List<MusicTrack> {
        return try {
            val body = JSONObject().apply {
                put("query", query)
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB")
                        put("clientVersion", "2.20250205.00.00")
                        put("hl", "en")
                        put("gl", "IN")
                    })
                })
            }
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                .header("Content-Type", "application/json")
                .header("User-Agent", YT_UA)
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .build()
            val text = NetClient.httpClient.newCall(req).execute().use { resp ->
                logD("webSearch($query) code=${resp.code}")
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string().orEmpty()
            }
            val seen = LinkedHashSet<String>()
            val out = ArrayList<MusicTrack>(limit)
            val m = Regex(""""videoRenderer"\s*:\s*\{\s*"videoId"\s*:\s*"([A-Za-z0-9_-]{11})"[\s\S]{0,900}?"text"\s*:\s*"([^"]+)"""").findAll(text)
            for (hit in m) {
                val vid = hit.groupValues[1]
                if (!seen.add(vid)) continue
                val title = hit.groupValues[2].trim().ifBlank { query }
                out.add(
                    MusicTrack(
                        id = "yt_$vid",
                        title = title,
                        artist = "YouTube",
                        album = "Music Video",
                        durationSec = 0,
                        imageUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                        youtubeUrl = "https://www.youtube.com/watch?v=$vid",
                        sourceTag = "YT VIDEO"
                    )
                )
                if (out.size >= limit) break
            }
            logD("webSearch($query) found=${out.size}")
            out
        } catch (err: Exception) {
            logE("webSearch($query) failed: ${err.message}", err)
            emptyList()
        }
    }

    /**
     * googlevideo.com embeds the minting client (`c=` / `cver=`) in the stream URL and rejects
     * mismatched User-Agents with HTTP 403. Match headers cleanly to the exact URL client.
     */
    fun mediaHeadersForUrl(url: String): Map<String, String> {
        val parsed = url.toHttpUrlOrNull() ?: return mapOf("User-Agent" to YT_UA)
        val host = parsed.host.lowercase(Locale.ROOT)
        if (!host.endsWith("googlevideo.com") && !host.contains("youtube")) {
            return if (host.contains("saavn")) {
                mapOf(
                    "User-Agent" to YT_UA,
                    "Referer" to "https://www.jiosaavn.com/"
                )
            } else {
                mapOf("User-Agent" to YT_UA)
            }
        }
        val client = parsed.queryParameter("c")?.uppercase(Locale.ROOT).orEmpty()
        val version = parsed.queryParameter("cver").orEmpty()
        return when {
            client.startsWith("IOS") -> mapOf(
                "User-Agent" to "com.google.ios.youtube/${version.ifBlank { "21.03.1" }} (iPhone16,2; U; CPU iOS 18_2 like Mac OS X;)"
            )
            client == "ANDROID_VR" -> mapOf(
                "User-Agent" to ANDROID_VR_UA
            )
            client == "ANDROID_MUSIC" -> mapOf(
                "User-Agent" to "com.google.android.apps.youtube.music/${version.ifBlank { "8.39.42" }} (Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002) gzip"
            )
            client.startsWith("ANDROID") -> mapOf(
                "User-Agent" to "com.google.android.youtube/${version.ifBlank { "20.10.38" }} (Linux; U; Android 14; en_US) gzip"
            )
            client == "VISIONOS" -> mapOf(
                "User-Agent" to VISIONOS_UA
            )
            client == "WEB_REMIX" -> mapOf(
                "User-Agent" to YT_UA,
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/"
            )
            client.startsWith("TVHTML5") -> mapOf(
                "User-Agent" to "Mozilla/5.0(SMART-TV; Linux; Tizen 4.0.0.2) AppleWebKit/605.1.15 (KHTML, like Gecko) SamsungBrowser/9.2 TV Safari/605.1.15",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            )
            client == "MWEB" -> mapOf(
                "User-Agent" to webViewUserAgent.ifBlank { YT_UA },
                "Origin" to "https://m.youtube.com",
                "Referer" to "https://m.youtube.com/"
            )
            client == "WEB" -> mapOf(
                "User-Agent" to webViewUserAgent.ifBlank { YT_UA },
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            )
            else -> mapOf(
                "User-Agent" to YT_UA,
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            )
        }
    }

    fun searchSongs(query: String, limit: Int = 18): List<MusicTrack> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        ensureInit()

        val ytItems = runCatching {
            val ext = ServiceList.YouTube.getSearchExtractor(
                q,
                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                ""
            )
            ext.fetchPage()
            ext.initialPage.items.filterIsInstance<StreamInfoItem>()
        }.getOrNull().orEmpty().ifEmpty {
            runCatching {
                val ext = ServiceList.YouTube.getSearchExtractor(
                    "$q song",
                    listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
                    ""
                )
                ext.fetchPage()
                ext.initialPage.items.filterIsInstance<StreamInfoItem>()
            }.getOrNull().orEmpty()
        }

        val npList = ytItems
            .asSequence()
            .filter { !it.isShortFormContent && it.duration in 30..1800 }
            .distinctBy { it.url }
            .take(limit)
            .map { item ->
                val vid = extractVideoId(item.url)
                val thumb = item.thumbnails
                    .maxByOrNull { it.width * it.height }
                    ?.url
                    ?.takeIf { it.isNotBlank() }
                    ?: if (vid.isNotBlank()) "https://i.ytimg.com/vi/$vid/hqdefault.jpg" else ""
                MusicTrack(
                    id = if (vid.isNotBlank()) "yt_$vid" else "yt_${item.url.hashCode()}",
                    title = item.name.orEmpty().trim().ifBlank { "YouTube Track" },
                    artist = item.uploaderName.orEmpty().trim().ifBlank { "YouTube Music" },
                    album = "YouTube Music",
                    durationSec = item.duration.toInt().coerceAtLeast(0),
                    imageUrl = thumb,
                    youtubeUrl = item.url,
                    sourceTag = "YT Music"
                )
            }
            .toList()
        if (npList.isNotEmpty()) return npList

        // Fallback: direct InnerTube WEB_REMIX search in case NewPipe search fails
        return searchViaInnerTube(q, limit)
    }

    private fun searchViaInnerTube(query: String, limit: Int): List<MusicTrack> {
        return runCatching {
            val body = JSONObject().apply {
                put("query", query)
                put("params", "EgWKAQIIAWoKEAMQBBAJEAoQBQ==")
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20250205.01.00")
                        put("hl", "en")
                        put("gl", "IN")
                    })
                })
            }
            val req = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                .header("Content-Type", "application/json")
                .header("User-Agent", YT_UA)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .build()
            val text = NetClient.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                resp.body?.string().orEmpty()
            }
            val seen = LinkedHashSet<String>()
            val out = ArrayList<MusicTrack>(limit)
            val m = Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{11})"[\s\S]{0,600}?"text"\s*:\s*"([^"]+)"""").findAll(text)
            for (hit in m) {
                val vid = hit.groupValues[1]
                if (!seen.add(vid)) continue
                val title = hit.groupValues[2].trim()
                if (title.length < 2 || title.equals("Songs", true) || title.equals("Videos", true)) continue
                out.add(
                    MusicTrack(
                        id = "yt_$vid",
                        title = title,
                        artist = "YouTube Music",
                        album = "YouTube Music",
                        durationSec = 0,
                        imageUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                        youtubeUrl = "https://www.youtube.com/watch?v=$vid",
                        sourceTag = "YT Music"
                    )
                )
                if (out.size >= limit) break
            }
            out
        }.getOrDefault(emptyList())
    }

    fun resolveAudioStream(youtubeUrl: String): Triple<String, Int, String>? {
        val all = resolveAudioStreams(youtubeUrl) ?: return null
        return Triple(all.highUrl, all.highBitrate, all.suffix)
    }

    fun resolveAudioStreams(youtubeUrl: String): ResolvedYouTubeAudio? {
        val cleanUrl = youtubeUrl.trim()
        if (cleanUrl.isBlank()) return null

        resolvedCache[cleanUrl]?.let { c ->
            if (System.currentTimeMillis() - c.ts < CACHE_TTL_MS && c.highUrl.isNotBlank()) {
                return c
            }
        }

        val lock = inFlightAudioLocks.getOrPut(cleanUrl) { Any() }
        synchronized(lock) {
            resolvedCache[cleanUrl]?.let { c ->
                if (System.currentTimeMillis() - c.ts < CACHE_TTL_MS && c.highUrl.isNotBlank()) {
                    return c
                }
            }

            // 1) Fast direct InnerTube (~200ms JSON): VISIONOS (full-file bypasses 1MB 403 gate) -> ANDROID -> ANDROID_VR -> IOS
            val vid = extractVideoId(cleanUrl)
            if (vid.isNotBlank()) {
                (resolveViaClient(vid, "VISIONOS")
                    ?: resolveViaClient(vid, "ANDROID")
                    ?: resolveViaClient(vid, "ANDROID_VR")
                    ?: resolveViaClient(vid, "IOS"))?.let { directRes ->
                    resolvedCache[cleanUrl] = directRes
                    return directRes
                }
            }

            // 2) Full NewPipeExtractor v0.27.1 resolver (JS n-deobfuscation when direct clients 403/fail)
            resolveViaNewPipe(cleanUrl)?.let { npRes ->
                resolvedCache[cleanUrl] = npRes
                return npRes
            }

            // 3) Final guaranteed fallback: Apple IOS HLS .m3u8 manifest
            if (vid.isNotBlank()) {
                resolveViaIosHls(vid)?.let { hlsRes ->
                    resolvedCache[cleanUrl] = hlsRes
                    return hlsRes
                }
            }
            return null
        }
    }

    private fun resolveViaNewPipe(cleanUrl: String): ResolvedYouTubeAudio? {
        ensureInit()
        return runCatching {
            val info = StreamInfo.getInfo(ServiceList.YouTube, cleanUrl)
            val streams = info.audioStreams
                .filter { it.isUrl && it.content.startsWith("http", true) }
            if (streams.isEmpty()) return@runCatching null

            val sorted: List<AudioStream> = streams.sortedWith(
                compareByDescending<AudioStream> { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                    .thenByDescending {
                        val s = it.format?.suffix.orEmpty().lowercase()
                        s == "m4a" || s == "mp4"
                    }
                    .thenByDescending { it.averageBitrate }
            )
            val best = sorted.take(5).firstOrNull { probeStreamPlayable(it.content) }
                ?: sorted.first()
            val mid = sorted.firstOrNull { it.averageBitrate in 90..150 }
                ?: sorted.getOrElse(sorted.size / 2) { best }
            val low = sorted.lastOrNull() ?: best
            val bitrate = best.averageBitrate.coerceAtLeast(128)
            val suffix = best.format?.suffix.orEmpty().ifBlank { "m4a" }
            ResolvedYouTubeAudio(
                highUrl = best.content,
                medUrl = mid.content,
                lowUrl = low.content,
                highBitrate = bitrate,
                suffix = suffix,
                ts = System.currentTimeMillis()
            )
        }.getOrNull()
    }

    fun resolveVideoStreams(youtubeUrl: String, allowWebViewFallback: Boolean = true): List<VideoQualityOption> {
        val cleanUrl = youtubeUrl.trim()
        if (cleanUrl.isBlank()) return emptyList()

        videoCache[cleanUrl]?.let { (ts, cached) ->
            if (System.currentTimeMillis() - ts < CACHE_TTL_MS && cached.isNotEmpty()) {
                return cached
            }
        }

        val vid = extractVideoId(cleanUrl)
        val out = LinkedHashMap<Int, VideoQualityOption>()
        var unverifiedFallback: List<VideoQualityOption> = emptyList()

        if (vid.isNotBlank()) {
            // Prefer ANDROID_VR -> IOS -> ANDROID -> VISIONOS
            for (clientName in listOf("ANDROID_VR", "IOS", "ANDROID", "VISIONOS")) {
                val parsed = fetchInnerTubePlayerJson(vid, clientName = clientName) ?: continue
                val sd = parsed.optJSONObject("streamingData") ?: continue
                val adaptive = sd.optJSONArray("adaptiveFormats")
                val muxed = sd.optJSONArray("formats")

                var bestAudio = ""
                if (adaptive != null) {
                    val audioCands = mutableListOf<Pair<Int, String>>()
                    for (i in 0 until adaptive.length()) {
                        val f = adaptive.optJSONObject(i) ?: continue
                        val mime = f.optString("mimeType")
                        val u = f.optString("url")
                        val br = f.optInt("bitrate", 0)
                        if (mime.contains("audio/mp4", true) && br >= 65_000 && u.startsWith("http", true)) {
                            audioCands.add(br to u)
                        }
                    }
                    audioCands.sortByDescending { it.first }
                    bestAudio = audioCands.take(2).firstOrNull { probeStreamPlayable(it.second) }?.second.orEmpty()
                    if (bestAudio.isBlank()) {
                        for (i in 0 until adaptive.length()) {
                            val f = adaptive.optJSONObject(i) ?: continue
                            val mime = f.optString("mimeType")
                            val u = f.optString("url")
                            val br = f.optInt("bitrate", 0)
                            if (mime.contains("audio", true) && br >= 65_000 && u.startsWith("http", true) && probeStreamPlayable(u)) {
                                bestAudio = u
                                break
                            }
                        }
                    }
                }

                // Prefer H.264 (avc1) adaptive MP4 up to 1080p first, then any video/mp4
                if (adaptive != null) {
                    for (avcOnly in listOf(true, false)) {
                        for (i in 0 until adaptive.length()) {
                            val f = adaptive.optJSONObject(i) ?: continue
                            val mime = f.optString("mimeType")
                            val h = f.optInt("height", 0)
                            val u = f.optString("url")
                            val isAvc = mime.contains("avc1", true)
                            if (mime.contains("video/mp4", true) && h in 360..1080 && u.startsWith("http", true)) {
                                if (avcOnly && !isAvc) continue
                                if (!out.containsKey(h)) {
                                    out[h] = VideoQualityOption(h, "${h}p HD", u, bestAudio, isMuxed = false)
                                }
                            }
                        }
                    }
                }

                // Muxed streams as guaranteed fallback (add any missing heights or lower key)
                if (muxed != null) {
                    for (i in 0 until muxed.length()) {
                        val f = muxed.optJSONObject(i) ?: continue
                        val h = f.optInt("height", 0)
                        val u = f.optString("url")
                        if (h >= 240 && u.startsWith("http", true)) {
                            if (!out.containsKey(h)) {
                                out[h] = VideoQualityOption(h, "${h}p", u, "", isMuxed = true)
                            } else if (h <= 480) {
                                // Keep a muxed emergency fallback preset in the list too
                                out[h - 1] = VideoQualityOption(h, "${h}p Direct", u, "", isMuxed = true)
                            }
                        }
                    }
                }

                if (out.isNotEmpty()) {
                    val ordered = out.values.sortedByDescending {
                        when {
                            it.height in 360..720 && it.isMuxed -> 3000 + it.height
                            it.height in 480..720 -> 2000 + it.height
                            it.isMuxed -> 1000 + it.height
                            else -> it.height
                        }
                    }
                    if (unverifiedFallback.isEmpty()) {
                        unverifiedFallback = ordered.take(6)
                    }
                    val verifiedList = ordered.take(6).filter { cand ->
                        probeStreamPlayable(cand.videoUrl) &&
                            (cand.isMuxed || cand.audioUrl.isBlank() || probeStreamPlayable(cand.audioUrl))
                    }
                    val hlsManifest = if (clientName == "IOS") {
                        sd.optString("hlsManifestUrl").orEmpty().trim().takeIf { it.startsWith("http", true) }
                    } else null
                    if (verifiedList.isNotEmpty()) {
                        out.clear()
                        verifiedList.forEach { v -> out[v.height] = v }
                        if (!hlsManifest.isNullOrBlank()) {
                            out.putIfAbsent(719, VideoQualityOption(720, "720p HLS", hlsManifest, "", isMuxed = true))
                        }
                        break
                    }
                    if (!hlsManifest.isNullOrBlank()) {
                        out.clear()
                        out[720] = VideoQualityOption(720, "720p HLS", hlsManifest, "", isMuxed = true)
                        break
                    }
                    out.clear()
                }
            }
            if (out.isEmpty()) {
                val iosJson = fetchInnerTubePlayerJson(vid, clientName = "IOS")
                val hls = iosJson?.optJSONObject("streamingData")?.optString("hlsManifestUrl").orEmpty().trim()
                if (hls.startsWith("http", true)) {
                    out[720] = VideoQualityOption(720, "720p HLS", hls, "", isMuxed = true)
                }
            }
        }

        // Fallback to NewPipe StreamInfo if InnerTube didn't return playable video streams
        if (out.isEmpty()) {
            try {
                ensureInit()
                val info = StreamInfo.getInfo(ServiceList.YouTube, cleanUrl)
                logD("NewPipe StreamInfo($cleanUrl): video=${info.videoStreams.size} videoOnly=${info.videoOnlyStreams.size} audio=${info.audioStreams.size}")
                val audio = info.audioStreams
                    .firstOrNull { it.isUrl && it.content.startsWith("http", true) && it.averageBitrate >= 65 }
                    ?.content.orEmpty()
                info.videoStreams.filter { it.isUrl && it.content.startsWith("http", true) && it.height >= 240 }.forEach { vs ->
                    out.putIfAbsent(vs.height, VideoQualityOption(vs.height, "${vs.height}p", vs.content, "", isMuxed = true))
                }
                info.videoOnlyStreams.filter { it.isUrl && it.content.startsWith("http", true) && it.height in 360..1080 }.forEach { vo ->
                    val suffix = vo.format?.suffix.orEmpty()
                    if (suffix.equals("mp4", true) || out.isEmpty()) {
                        out.putIfAbsent(vo.height, VideoQualityOption(vo.height, "${vo.height}p HD", vo.content, audio, isMuxed = false))
                    }
                }
            } catch (e: Exception) {
                logE("NewPipe StreamInfo($cleanUrl) failed: ${e.javaClass.simpleName}: ${e.message}")
            }
        }

        if (out.isEmpty() && unverifiedFallback.isNotEmpty()) {
            unverifiedFallback.forEach { v -> out[v.height] = v }
        }
        if (out.isEmpty() && allowWebViewFallback && vid.isNotBlank()) {
            val ctx = appContext
            if (ctx != null) {
                val wvOpts = runCatching {
                    YouTubeWebViewExtractor.extractVideoStreams(ctx, vid)
                }.getOrDefault(emptyList())
                wvOpts.forEach { v -> out[v.height] = v }
            }
        }

        val sorted = out.values.sortedByDescending { it.height }
        if (sorted.isNotEmpty()) {
            videoCache[cleanUrl] = System.currentTimeMillis() to sorted
        }
        return sorted
    }

    fun resolvePlayableVideoForTrack(title: String, artist: String, existingYoutubeUrl: String): List<VideoQualityOption> {
        logD("resolvePlayableVideoForTrack title='$title' artist='$artist' yt='$existingYoutubeUrl'")
        if (existingYoutubeUrl.isNotBlank()) {
            val direct = resolveVideoStreams(existingYoutubeUrl, allowWebViewFallback = false)
            if (direct.isNotEmpty()) return direct
        }
        val cleanTitle = title.replace(Regex("""\([^)]*\)|\[[^\]]*]"""), "").trim()
        val rawArtist = artist.substringBefore(",").trim()
        val cleanArtist = if (rawArtist.equals("Spotify Artist", true) ||
            rawArtist.equals("Device Artist", true) ||
            rawArtist.equals("Unknown", true) ||
            rawArtist.equals("Various Artists", true)
        ) "" else rawArtist
        val q = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        if (q.isBlank()) {
            return if (existingYoutubeUrl.isNotBlank()) resolveVideoStreams(existingYoutubeUrl, allowWebViewFallback = true) else emptyList()
        }
        val webDirect = searchVideosViaWebInnerTube("$q official music video", limit = 4)
        for (v in webDirect.take(2)) {
            val streams = resolveVideoStreams(v.youtubeUrl, allowWebViewFallback = false)
            if (streams.isNotEmpty()) return streams
        }
        val videos = if (webDirect.isEmpty()) searchMusicVideos(q, limit = 3) else emptyList()
        for (v in videos.take(2)) {
            val streams = resolveVideoStreams(v.youtubeUrl, allowWebViewFallback = false)
            if (streams.isNotEmpty()) return streams
        }
        val bestCandidateUrl = existingYoutubeUrl.ifBlank {
            webDirect.firstOrNull()?.youtubeUrl
                ?: videos.firstOrNull()?.youtubeUrl
                ?: searchSongs(q, limit = 2).firstOrNull()?.youtubeUrl
                ?: if (cleanTitle.isNotBlank() && cleanTitle != q) {
                    searchVideosViaWebInnerTube("$cleanTitle official video", limit = 1).firstOrNull()?.youtubeUrl
                        ?: searchSongs(cleanTitle, limit = 1).firstOrNull()?.youtubeUrl
                } else null
        }.orEmpty()
        if (bestCandidateUrl.isNotBlank()) {
            val wvStreams = resolveVideoStreams(bestCandidateUrl, allowWebViewFallback = true)
            if (wvStreams.isNotEmpty()) return wvStreams
        }
        return emptyList()
    }

    private fun getVisitorData(): String {
        if (cachedVisitorData.isNotBlank() && System.currentTimeMillis() - visitorTs < 6 * 60 * 60 * 1000L) {
            return cachedVisitorData
        }
        val fromApi = runCatching {
            val body = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "ANDROID")
                        put("clientVersion", "20.10.38")
                        put("hl", "en")
                        put("gl", "IN")
                    })
                })
            }
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                .header("Content-Type", "application/json")
                .header("User-Agent", ANDROID_UA)
                .build()
            NetClient.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching ""
                val v = JSONObject(resp.body?.string().orEmpty())
                    .optJSONObject("responseContext")
                    ?.optString("visitorData")
                    .orEmpty()
                if (v.isNotBlank()) {
                    cachedVisitorData = v
                    visitorTs = System.currentTimeMillis()
                }
                v
            }
        }.getOrDefault("")
        if (fromApi.isNotBlank()) return fromApi

        return runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/")
                .header("User-Agent", YT_UA)
                .build()
            NetClient.httpClient.newCall(req).execute().use { resp ->
                val html = resp.body?.string().orEmpty()
                val m = Regex(""""visitorData"\s*:\s*"([^"]+)"""").find(html)
                val v = m?.groupValues?.getOrNull(1).orEmpty()
                if (v.isNotBlank()) {
                    cachedVisitorData = v
                    visitorTs = System.currentTimeMillis()
                }
                v
            }
        }.getOrDefault(cachedVisitorData)
    }

    private fun fetchInnerTubePlayerJson(videoId: String, clientName: String = "ANDROID"): JSONObject? {
        return runCatching {
            val visitor = getVisitorData()
            val clientObj = JSONObject().apply {
                when (clientName) {
                    "VISIONOS" -> {
                        put("clientName", "VISIONOS")
                        put("clientVersion", "0.1")
                        put("deviceMake", "Apple")
                        put("deviceModel", "RealityDevice14,1")
                        put("osName", "visionOS")
                        put("osVersion", "1.3.21O771")
                    }
                    "IOS" -> {
                        put("clientName", "IOS")
                        put("clientVersion", "21.03.1")
                        put("deviceMake", "Apple")
                        put("deviceModel", "iPhone16,2")
                        put("osName", "iPhone")
                        put("osVersion", "18.2.0.22C152")
                    }
                    "ANDROID_VR" -> {
                        put("clientName", "ANDROID_VR")
                        put("clientVersion", "1.65.10")
                        put("osName", "Android")
                        put("osVersion", "12L")
                        put("deviceMake", "Oculus")
                        put("deviceModel", "Quest 3")
                        put("androidSdkVersion", 32)
                    }
                    else -> {
                        put("clientName", "ANDROID")
                        put("clientVersion", "20.10.38")
                        put("osName", "Android")
                        put("osVersion", "14")
                        put("androidSdkVersion", 34)
                    }
                }
                put("hl", "en")
                put("gl", "IN")
                if (visitor.isNotBlank()) put("visitorData", visitor)
            }
            val bodyJson = JSONObject().apply {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                put("context", JSONObject().apply { put("client", clientObj) })
            }
            val (ua, idHdr, verHdr) = when (clientName) {
                "VISIONOS" -> Triple(VISIONOS_UA, "101", "0.1")
                "IOS" -> Triple(
                    "com.google.ios.youtube/21.03.1 (iPhone16,2; U; CPU iOS 18_2 like Mac OS X;)",
                    "5",
                    "21.03.1"
                )
                "ANDROID_VR" -> Triple(ANDROID_VR_UA, "28", "1.65.10")
                else -> Triple(ANDROID_UA, "3", "20.10.38")
            }
            val reqBuilder = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                .header("Content-Type", "application/json")
                .header("User-Agent", ua)
                .header("X-YouTube-Client-Name", idHdr)
                .header("X-YouTube-Client-Version", verHdr)
            if (visitor.isNotBlank()) {
                reqBuilder.header("X-Goog-Visitor-Id", visitor)
            }
            val json = NetClient.httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                JSONObject(resp.body?.string().orEmpty())
            } ?: return@runCatching null
            val status = json.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
            logD("playerJson($videoId, $clientName) status=$status")
            if (status != "OK") return@runCatching null
            json
        }.getOrNull()
    }

    private fun resolveViaClient(videoId: String, clientName: String): ResolvedYouTubeAudio? {
        return parseAdaptiveAudioFromPlayerJson(fetchInnerTubePlayerJson(videoId, clientName = clientName))
    }

    private fun resolveViaIosHls(videoId: String): ResolvedYouTubeAudio? {
        val json = fetchInnerTubePlayerJson(videoId, clientName = "IOS") ?: return null
        val hls = json.optJSONObject("streamingData")?.optString("hlsManifestUrl").orEmpty().trim()
        if (!hls.startsWith("http", true)) return null
        return ResolvedYouTubeAudio(
            highUrl = hls,
            medUrl = hls,
            lowUrl = hls,
            highBitrate = 160,
            suffix = "m3u8",
            ts = System.currentTimeMillis()
        )
    }

    private fun parseAdaptiveAudioFromPlayerJson(json: JSONObject?): ResolvedYouTubeAudio? {
        if (json == null) return null
        return runCatching {
            val sd = json.optJSONObject("streamingData") ?: return@runCatching null
            val adaptive = sd.optJSONArray("adaptiveFormats")
            val muxed = sd.optJSONArray("formats")
            data class Fmt(val url: String, val mime: String, val bitrate: Int)
            val candidates = mutableListOf<Fmt>()
            if (adaptive != null) {
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    val u = f.optString("url")
                    if (mime.contains("audio", true) && u.startsWith("http", true)) {
                        candidates.add(Fmt(u, mime, f.optInt("bitrate", 128000)))
                    }
                }
            }
            // Add muxed MP4 (e.g. itag=18) as valid audio container fallback if adaptive is PO-Token gated at 1MB
            if (muxed != null) {
                for (i in 0 until muxed.length()) {
                    val f = muxed.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    val u = f.optString("url")
                    if (mime.contains("mp4", true) && u.startsWith("http", true)) {
                        candidates.add(Fmt(u, "audio/mp4-muxed", 96000))
                    }
                }
            }
            if (candidates.isEmpty()) return@runCatching null

            // Filter out ultra-low (<65kbps) formats such as itag=139 which 403 at chunk reads
            val usable = candidates.filter { it.bitrate >= 65_000 }.ifEmpty { candidates }
            val sorted = usable.sortedWith(
                compareByDescending<Fmt> { !it.mime.endsWith("-muxed") }
                    .thenByDescending { it.mime.contains("mp4", true) || it.mime.contains("m4a", true) }
                    .thenByDescending { it.bitrate }
            )
            val primaryCand = sorted.firstOrNull { !it.mime.endsWith("-muxed") && (it.bitrate / 1000) in 110..200 } ?: sorted.first()
            val best = if (probeStreamPlayable(primaryCand.url)) {
                primaryCand
            } else {
                sorted.firstOrNull { it.url != primaryCand.url && probeStreamPlayable(it.url) } ?: return@runCatching null
            }
            val mid = sorted.firstOrNull { (it.bitrate / 1000) in 90..150 } ?: best
            val low = sorted.lastOrNull() ?: best
            val kbps = (best.bitrate / 1000).coerceAtLeast(96)
            val suffix = if (best.mime.contains("webm", true)) "webm" else "m4a"
            ResolvedYouTubeAudio(
                highUrl = best.url,
                medUrl = mid.url,
                lowUrl = low.url,
                highBitrate = kbps,
                suffix = suffix,
                ts = System.currentTimeMillis()
            )
        }.getOrNull()
    }

    private fun probeRangeOk(url: String, hdrs: Map<String, String>, range: String): Boolean {
        return runCatching {
            val rb = Request.Builder()
                .url(url)
                .header("Range", range)
            hdrs.forEach { (k, v) -> rb.header(k, v) }
            NetClient.fastHttpClient.newCall(rb.build()).execute().use { resp ->
                resp.code in 200..299
            }
        }.getOrDefault(false)
    }

    private fun probeStreamPlayable(url: String): Boolean {
        val hdrs = mediaHeadersForUrl(url)
        if (!probeRangeOk(url, hdrs, "bytes=0-1023")) return false
        val clen = url.toHttpUrlOrNull()?.queryParameter("clen")?.toLongOrNull() ?: 0L
        // Check past the 1MB BotGuard/POT cutoff so copyrighted YT tracks fail fast before 45s playback freeze
        if (clen > 1_200_000L && url.contains("googlevideo.com", true)) {
            if (!probeRangeOk(url, hdrs, "bytes=1048576-1049599")) return false
        }
        return true
    }

    fun downloadUrlToken(youtubeUrl: String): String = "ytdl://$youtubeUrl"

    private fun extractVideoId(url: String): String {
        Regex("""(?:v=|youtu\.be/|shorts/)([A-Za-z0-9_-]{11})""").find(url)?.let {
            return it.groupValues[1]
        }
        return ""
    }

    private object OkHttpNpDownloader : Downloader() {
        @Throws(IOException::class, ReCaptchaException::class)
        override fun execute(request: NpRequest): NpResponse {
            val method = request.httpMethod()
            val url = request.url()
            val data = request.dataToSend()
            val contentType = request.headers()["Content-Type"]?.firstOrNull()?.toMediaTypeOrNull()
            val body = data?.toRequestBody(contentType)

            val rb = Request.Builder()
                .url(url)
                .method(method, body)

            val hasUa = request.headers().keys.any { it.equals("User-Agent", ignoreCase = true) }
            if (!hasUa) {
                rb.header("User-Agent", YT_UA)
            }

            request.headers().forEach { (k, values) ->
                if (values.size == 1) {
                    rb.header(k, values[0])
                } else if (values.size > 1) {
                    rb.removeHeader(k)
                    values.forEach { v -> rb.addHeader(k, v) }
                }
            }

            NetClient.httpClient.newCall(rb.build()).execute().use { resp ->
                if (resp.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", url)
                }
                val respBody = resp.body?.string().orEmpty()
                val latestUrl = resp.request.url.toString()
                return NpResponse(
                    resp.code,
                    resp.message,
                    resp.headers.toMultimap(),
                    respBody,
                    latestUrl
                )
            }
        }
    }
}
