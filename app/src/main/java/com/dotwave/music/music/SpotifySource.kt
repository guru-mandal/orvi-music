package com.dotwave.music.music

import com.dotwave.music.utils.NetClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Keyless Spotify public embed extractor (reads `__NEXT_DATA__` hydrated JSON from
 * `open.spotify.com/embed/playlist/...` & `/embed/track/...`). Provides real Spotify
 * editorial playlists, Global/India charts, custom Spotify URL imports, and high-res artwork.
 * Full-length audio playback is matched transparently via 320kbps JioSaavn / YouTube Music.
 */
object SpotifySource {

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private const val CACHE_TTL_MS = 30 * 60 * 1000L

    data class EditorialSpec(
        val playlistId: String,
        val title: String,
        val subtitle: String
    )

    val editorialSpecs = listOf(
        EditorialSpec("37i9dQZF1DX0XUfTFmNBRM", "Hot Hits Hindi", "Spotify • Most Streamed Hindi"),
        EditorialSpec("37i9dQZEVXbLZ52XmnySJg", "Top 50 - India", "Spotify Charts • Daily Viral"),
        EditorialSpec("37i9dQZF1DX5cZuAHLNjGz", "Punjabi 101", "Spotify • Biggest Punjabi Bangers"),
        EditorialSpec("37i9dQZF1DXdpQPPZq3F7n", "Bollywood Mush", "Spotify • Romantic Love Songs"),
        EditorialSpec("37i9dQZF1DXbVhgADFy3im", "Trending Now India", "Spotify • Rising Viral Tracks"),
        EditorialSpec("37i9dQZF1DX5q67ZpWyRrZ", "Indie India", "Spotify • Acoustic & Indie Stars"),
        EditorialSpec("37i9dQZF1DWXtlo6ENS92N", "Bollywood Central", "Spotify • Essential Hindi Hits"),
        EditorialSpec("37i9dQZF1DXd8cOUiye1o2", "New Music Hindi", "Spotify • Fresh Bollywood Drops"),
        EditorialSpec("37i9dQZF1DXcBWIGoYBM5M", "Today's Top Hits", "Spotify • Global Pop Frontline"),
        EditorialSpec("37i9dQZEVXbMDoHDwVN2tF", "Top 50 - Global", "Spotify Charts • Worldwide #1"),
        EditorialSpec("37i9dQZF1DX4WYpdgoIcn6", "Chill Hits", "Spotify • Smooth & Easy Listening"),
        EditorialSpec("37i9dQZF1DX3rxVfibe1L0", "Mood Booster", "Spotify • Feel Good Positivity"),
        EditorialSpec("37i9dQZF1DX4dyzvuaRJ0n", "mint", "Spotify • Electronic & Dance Drops"),
        EditorialSpec("37i9dQZF1DWWQRwui0ExPn", "lofi beats", "Spotify • Chill Beats to Relax")
    )

    private data class CachedPlaylist(val ts: Long, val cover: String, val tracks: List<MusicTrack>)
    private val playlistCache = ConcurrentHashMap<String, CachedPlaylist>()
    private val trackCoverCache = ConcurrentHashMap<String, String>()

    fun clearCache() {
        playlistCache.clear()
        trackCoverCache.clear()
    }

    fun extractSpotifyPlaylistId(input: String): String? {
        val m = Regex("""open\.spotify\.com/playlist/([A-Za-z0-9]{16,28})""").find(input)
            ?: Regex("""spotify:playlist:([A-Za-z0-9]{16,28})""").find(input)
        return m?.groupValues?.getOrNull(1)
    }

    fun extractSpotifyTrackId(input: String): String? {
        val m = Regex("""open\.spotify\.com/track/([A-Za-z0-9]{16,28})""").find(input)
            ?: Regex("""spotify:track:([A-Za-z0-9]{16,28})""").find(input)
        return m?.groupValues?.getOrNull(1)
    }

    fun fetchPlaylistTracks(playlistId: String): Pair<String, List<MusicTrack>> {
        val cleanId = playlistId.removePrefix("sp_pl_").trim()
        if (cleanId.isBlank()) return "" to emptyList()

        playlistCache[cleanId]?.let { c ->
            if (System.currentTimeMillis() - c.ts < CACHE_TTL_MS && c.tracks.isNotEmpty()) {
                return c.cover to c.tracks
            }
        }

        val entity = fetchEmbedEntity("playlist", cleanId) ?: return "" to emptyList()
        val plTitle = entity.optString("title", "Spotify Mix").ifBlank { "Spotify Mix" }
        val coverArr = entity.optJSONObject("coverArt")?.optJSONArray("sources")
        val plCover = coverArr?.optJSONObject(0)?.optString("url").orEmpty()
        val arr = entity.optJSONArray("trackList") ?: return plCover to emptyList()

        val tracks = ArrayList<MusicTrack>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val uri = o.optString("uri")
            val spId = uri.substringAfterLast(":").ifBlank { "${cleanId}_$i" }
            val title = o.optString("title").trim()
            val artist = o.optString("subtitle").trim().ifBlank { "Spotify Artist" }
            val durSec = (o.optLong("duration", 0L) / 1000L).toInt().coerceAtLeast(0)
            if (title.isBlank()) continue
            val cachedArt = trackCoverCache[spId].orEmpty().ifBlank { plCover }
            tracks.add(
                MusicTrack(
                    id = "sp_$spId",
                    title = title,
                    artist = artist,
                    album = plTitle,
                    durationSec = durSec,
                    imageUrl = cachedArt,
                    permaUrl = "https://open.spotify.com/track/$spId",
                    sourceTag = "Spotify",
                    bitrateKbps = 320
                )
            )
        }
        if (tracks.isNotEmpty()) {
            playlistCache[cleanId] = CachedPlaylist(System.currentTimeMillis(), plCover, tracks)
        }
        return plCover to tracks
    }

    fun fetchTrackById(trackId: String): MusicTrack? {
        val cleanId = trackId.removePrefix("sp_").trim()
        if (cleanId.isBlank()) return null
        val entity = fetchEmbedEntity("track", cleanId) ?: return null
        val title = entity.optString("title").ifBlank { entity.optString("name") }.trim()
        if (title.isBlank()) return null
        val artistsArr = entity.optJSONArray("artists")
        val artists = buildList {
            if (artistsArr != null) {
                for (i in 0 until artistsArr.length()) {
                    artistsArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.joinToString(", ").ifBlank { "Spotify Artist" }
        val imgArr = entity.optJSONObject("visualIdentity")?.optJSONArray("image")
        var artUrl = ""
        if (imgArr != null && imgArr.length() > 0) {
            var bestW = -1
            for (i in 0 until imgArr.length()) {
                val imgObj = imgArr.optJSONObject(i) ?: continue
                val w = imgObj.optInt("maxWidth", 0)
                val u = imgObj.optString("url")
                if (u.startsWith("http", true) && w >= bestW) {
                    bestW = w
                    artUrl = u
                }
            }
        }
        if (artUrl.isNotBlank()) trackCoverCache[cleanId] = artUrl
        val durSec = (entity.optLong("duration", 0L) / 1000L).toInt().coerceAtLeast(0)
        return MusicTrack(
            id = "sp_$cleanId",
            title = title,
            artist = artists,
            album = "Spotify",
            durationSec = durSec,
            imageUrl = artUrl,
            permaUrl = "https://open.spotify.com/track/$cleanId",
            sourceTag = "Spotify",
            bitrateKbps = 320
        )
    }

    suspend fun fetchEditorialHome(): Pair<List<MusicCollection>, List<MusicTrack>> = coroutineScope {
        val defs = editorialSpecs.map { spec ->
            async {
                val (cover, tracks) = runCatching { fetchPlaylistTracks(spec.playlistId) }.getOrDefault("" to emptyList())
                Triple(spec, cover, tracks)
            }
        }
        val collections = mutableListOf<MusicCollection>()
        val topTracks = mutableListOf<MusicTrack>()
        defs.forEachIndexed { idx, d ->
            val (spec, cover, tracks) = d.await()
            if (tracks.isNotEmpty() || cover.isNotBlank()) {
                collections.add(
                    MusicCollection(
                        id = "sp_pl_${spec.playlistId}",
                        title = spec.title,
                        subtitle = spec.subtitle,
                        imageUrl = cover.ifBlank { tracks.firstOrNull()?.imageUrl.orEmpty() },
                        type = "spotify_playlist"
                    )
                )
            }
            if (idx <= 1) topTracks.addAll(tracks.take(15))
        }
        val deduped = topTracks.distinctBy { it.id }
        // Enrich top 6 Spotify lead tracks with crisp 640px individual cover art in parallel
        val enrichedTop = deduped.take(6).map { tr ->
            async {
                val art = fetchTrackArtworkFast(tr.id.removePrefix("sp_"))
                if (art.isNotBlank()) tr.copy(imageUrl = art) else tr
            }
        }.map { it.await() }
        val finalTracks = enrichedTop + deduped.drop(6)
        collections to finalTracks
    }

    fun fetchTrackArtworkFast(cleanSpotifyId: String): String {
        if (cleanSpotifyId.isBlank() || cleanSpotifyId.contains("_")) return ""
        trackCoverCache[cleanSpotifyId]?.let { return it }
        val tr = fetchTrackById(cleanSpotifyId)
        return tr?.imageUrl.orEmpty()
    }

    fun searchCachedPlaylists(query: String, limit: Int = 24): List<MusicTrack> {
        val q = query.trim().lowercase()
        if (q.isBlank()) return emptyList()
        val words = q.split(Regex("""\s+""")).filter { it.length >= 2 }
        return playlistCache.values
            .flatMap { it.tracks }
            .distinctBy { it.id }
            .filter { tr ->
                val hay = "${tr.title} ${tr.artist} ${tr.album}".lowercase()
                hay.contains(q) || (words.isNotEmpty() && words.all { hay.contains(it) })
            }
            .take(limit)
    }

    private fun fetchEmbedEntity(kind: String, id: String): JSONObject? {
        return runCatching {
            val req = Request.Builder()
                .url("https://open.spotify.com/embed/$kind/$id")
                .header("User-Agent", UA)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            val html = NetClient.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string().orEmpty()
            }
            val m = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL))
                .find(html) ?: return@runCatching null
            val root = JSONObject(m.groupValues[1])
            root.optJSONObject("props")
                ?.optJSONObject("pageProps")
                ?.optJSONObject("state")
                ?.optJSONObject("data")
                ?.optJSONObject("entity")
        }.getOrNull()
    }
}
