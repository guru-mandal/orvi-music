package com.orvimusic.guru.playback

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Lightweight SponsorBlock auto-skipper for YouTube / YouTube Music tracks.
 * Fetches community skip segments (sponsor, intro, outro, selfpromo, interaction,
 * music_offtopic) in the background, caches them per video ID, and exposes a
 * lock-free lookup for the playback position ticker.
 */
internal object SponsorBlockSkipper {
    private const val TAG = "SponsorBlockSkipper"
    private const val API_BASE = "https://sponsor.ajay.app/api/skipSegments"
    private const val CATEGORIES = "[\"sponsor\",\"intro\",\"outro\",\"selfpromo\",\"interaction\",\"music_offtopic\"]"
    private const val MIN_SEGMENT_MS = 1_500L
    private const val MAX_CACHE_SIZE = 200

    data class SkipSegment(val startMs: Long, val endMs: Long, val category: String)

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = ConcurrentHashMap<String, List<SkipSegment>>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    @Volatile private var activeVideoId: String? = null
    private val skippedStarts = ConcurrentHashMap.newKeySet<Long>()

    private val YT_VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")

    /** Pre-fetches segments for [videoId] if it is a valid YouTube ID and not already cached. */
    fun ensureLoaded(videoId: String?) {
        val id = videoId?.takeIf { YT_VIDEO_ID.matches(it) } ?: return
        if (activeVideoId != id) {
            activeVideoId = id
            skippedStarts.clear()
        }
        if (cache.containsKey(id) || !inFlight.add(id)) return
        scope.launch {
            try {
                val encodedCats = URLEncoder.encode(CATEGORIES, "UTF-8")
                val url = "$API_BASE?videoID=$id&categories=$encodedCats"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "OrviMusic/1.0 (https://github.com/guru-mandal/orvi-music)")
                    .get()
                    .build()
                val segments = client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        emptyList()
                    } else {
                        parseSegments(response.body?.string().orEmpty())
                    }
                }
                if (cache.size >= MAX_CACHE_SIZE) cache.clear()
                cache[id] = segments
            } catch (e: Exception) {
                Log.d(TAG, "SponsorBlock fetch skipped for $id: ${e.message}")
                cache[id] = emptyList()
            } finally {
                inFlight.remove(id)
            }
        }
    }

    /**
     * Returns the target position (ms) to seek to if [positionMs] falls inside an
     * unskipped SponsorBlock segment for [videoId], or null otherwise.
     */
    fun skipTargetMs(videoId: String?, positionMs: Long): Long? {
        val id = videoId?.takeIf { YT_VIDEO_ID.matches(it) } ?: return null
        if (positionMs < 1_500L && skippedStarts.isNotEmpty()) {
            skippedStarts.clear()
        }
        val segments = cache[id] ?: return null
        for (seg in segments) {
            if (positionMs >= seg.startMs && positionMs < seg.endMs - 800L) {
                if (skippedStarts.add(seg.startMs)) {
                    return seg.endMs
                }
                return null
            }
        }
        return null
    }

    private fun parseSegments(body: String): List<SkipSegment> {
        if (body.isBlank() || body == "[]") return emptyList()
        return runCatching {
            val array = JSONArray(body)
            val result = mutableListOf<SkipSegment>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val seg = obj.optJSONArray("segment") ?: continue
                if (seg.length() < 2) continue
                val startMs = (seg.optDouble(0, 0.0) * 1000.0).toLong().coerceAtLeast(0L)
                val endMs = (seg.optDouble(1, 0.0) * 1000.0).toLong()
                if (endMs - startMs < MIN_SEGMENT_MS) continue
                val category = obj.optString("category", "sponsor")
                result += SkipSegment(startMs, endMs, category)
            }
            result.sortedBy { it.startMs }
        }.getOrDefault(emptyList())
    }
}
