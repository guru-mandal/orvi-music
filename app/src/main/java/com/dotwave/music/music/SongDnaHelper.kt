package com.dotwave.music.music

import com.dotwave.music.utils.NetClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Echo-Music inspired Song DNA & Artist Bio resolver using Wikipedia REST + Search APIs
 * with clean fallbacks for regional & international music tracks.
 */
object SongDnaHelper {

    data class WikiSummary(
        val title: String,
        val extract: String,
        val thumbnailUrl: String = ""
    )

    suspend fun fetchSongDna(track: MusicTrack): SongDnaInfo = withContext(Dispatchers.IO) {
        val primaryArtist = track.artist
            .split(",", "&", " x ", " feat.", " ft.")
            .firstOrNull()?.trim().orEmpty()
        val cleanTitle = track.title
            .replace(Regex("""\s*\([^)]*\)"""), " ")
            .replace(Regex("""\s*\[[^\]]*]"""), " ")
            .substringBefore("|")
            .trim()

        val artistSummary = if (primaryArtist.isNotBlank()) fetchArtistBio(primaryArtist) else null
        val songSummary = fetchSongStory(cleanTitle, primaryArtist, track.album)

        SongDnaInfo(
            trackTitle = track.title,
            artistName = primaryArtist.ifBlank { track.artist },
            albumTitle = track.album.ifBlank { "Single" },
            releaseYear = track.year,
            artistBio = artistSummary?.extract.orEmpty(),
            artistAvatarUrl = artistSummary?.thumbnailUrl?.takeIf { it.isNotBlank() } ?: track.imageUrl,
            songStoryTitle = songSummary?.title ?: "Behind \"$cleanTitle\"",
            songStory = songSummary?.extract.orEmpty(),
            sourceTag = track.displayQualityBadge()
        )
    }

    suspend fun fetchArtistBio(artistName: String): WikiSummary? = withContext(Dispatchers.IO) {
        val q = artistName.trim()
        if (q.isBlank()) return@withContext null
        val candidates = listOf(q, "$q (singer)", "$q (musician)", "$q (rapper)", "$q (band)")
        for (c in candidates) {
            val s = fetchSummary(c)
            if (s != null && looksMusicRelated(s.extract)) return@withContext s
        }
        searchWikipedia(
            "$q singer musician artist",
            listOf("singer", "musician", "rapper", "composer", "playback", "artist", "band", "music")
        )
    }

    private fun fetchSongStory(title: String, artist: String, album: String): WikiSummary? {
        if (title.isBlank()) return null
        val cleanAlbum = album.replace(Regex("""\s*\([^)]*\)"""), "").trim()
        val directCandidates = buildList {
            if (artist.isNotBlank()) {
                add("$title ($artist song)")
                add("$title (song)")
            } else {
                add("$title (song)")
            }
            if (cleanAlbum.isNotBlank() && !cleanAlbum.equals(title, true)) {
                add("$cleanAlbum (soundtrack)")
                add("$cleanAlbum (film)")
                add(cleanAlbum)
            }
            add(title)
        }
        for (cand in directCandidates) {
            val s = fetchSummary(cand)
            if (s != null && looksMusicRelated(s.extract)) return s
        }
        return searchWikipedia(
            "$title $artist song",
            listOf("song", "single", "track", "album", "soundtrack", "released", "recorded", "singer", artist.lowercase())
        )
    }

    private fun looksMusicRelated(extract: String): Boolean {
        val low = extract.lowercase()
        if (low.contains("may refer to:")) return false
        return listOf("singer", "song", "music", "album", "soundtrack", "playback", "composer", "rapper", "band", "film", "released", "recorded")
            .any { low.contains(it) }
    }

    private fun fetchSummary(pageTitle: String): WikiSummary? {
        return runCatching {
            val slug = URLEncoder.encode(pageTitle.trim().replace(" ", "_"), "UTF-8").replace("+", "%20")
            val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$slug"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Orvi/1.0 (Android Music App)")
                .build()
            NetClient.fastHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val root = JSONObject(resp.body?.string().orEmpty())
                val extract = root.optString("extract", "").trim()
                if (extract.isBlank() || extract.contains("may refer to", ignoreCase = true)) return@runCatching null
                val thumb = root.optJSONObject("thumbnail")?.optString("source").orEmpty()
                WikiSummary(
                    title = root.optString("title", pageTitle),
                    extract = extract,
                    thumbnailUrl = thumb
                )
            }
        }.getOrNull()
    }

    private fun searchWikipedia(query: String, keywords: List<String>): WikiSummary? {
        return runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val url = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$enc&utf8=&format=json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Orvi/1.0 (Android Music App)")
                .build()
            NetClient.fastHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val arr = JSONObject(resp.body?.string().orEmpty())
                    .optJSONObject("query")?.optJSONArray("search") ?: return@runCatching null
                for (i in 0 until minOf(arr.length(), 4)) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.optString("title", "")
                    val snippet = item.optString("snippet", "").lowercase()
                    if (keywords.isEmpty() || keywords.any { kw -> kw.isNotBlank() && (snippet.contains(kw) || title.lowercase().contains(kw)) }) {
                        val s = fetchSummary(title)
                        if (s != null) return@runCatching s
                    }
                }
                null
            }
        }.getOrNull()
    }
}
