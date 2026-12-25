package com.dotwave.music.music

import com.dotwave.music.utils.NetClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap

/**
 * Echo-Music SponsorBlock helper: fetches community non-music segments
 * (intro, outro, sponsor, interaction, music_offtopic) for YouTube tracks
 * so Orvi can auto-skip silent intros and talking segments seamlessly.
 */
object SponsorBlockHelper {

    data class SkipSegment(
        val startMs: Long,
        val endMs: Long,
        val category: String
    )

    private val cache = ConcurrentHashMap<String, List<SkipSegment>>()
    private val videoIdRegex = Regex("""(?:v=|youtu\.be/|shorts/)([A-Za-z0-9_-]{11})""")

    fun extractVideoId(track: MusicTrack): String? {
        if (track.youtubeUrl.isNotBlank()) {
            videoIdRegex.find(track.youtubeUrl)?.groupValues?.getOrNull(1)?.let { return it }
        }
        if (track.id.startsWith("yt_") && track.id.length == 14) {
            return track.id.removePrefix("yt_")
        }
        return null
    }

    suspend fun getSkipSegments(videoId: String): List<SkipSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        cache[videoId]?.let { return@withContext it }

        val result = runCatching {
            val cats = """["sponsor","intro","outro","interaction","selfpromo","music_offtopic"]"""
            val encodedCats = java.net.URLEncoder.encode(cats, "UTF-8")
            val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=$encodedCats"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Orvi/1.0")
                .build()
            NetClient.fastHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return@runCatching emptyList()
                val arr = JSONArray(raw)
                val out = mutableListOf<SkipSegment>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val seg = obj.optJSONArray("segment") ?: continue
                    if (seg.length() < 2) continue
                    val sMs = (seg.optDouble(0, 0.0) * 1000.0).toLong()
                    val eMs = (seg.optDouble(1, 0.0) * 1000.0).toLong()
                    if (eMs > sMs + 800L) {
                        out.add(SkipSegment(sMs, eMs, obj.optString("category", "skip")))
                    }
                }
                out
            }
        }.getOrDefault(emptyList())

        cache[videoId] = result
        result
    }
}
