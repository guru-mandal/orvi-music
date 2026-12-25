package com.dotwave.music.music

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent Music Library store for user custom playlists, followed artists,
 * and search history inside `nexplay_music_prefs` without disrupting existing
 * liked/recent/offline data.
 */
object MusicLibraryStore {

    private const val PREFS_NAME = "nexplay_music_prefs"
    private const val KEY_PLAYLISTS = "user_playlists_json_v1"
    private const val KEY_FOLLOWED_ARTISTS = "followed_artists_json_v1"
    private const val KEY_SEARCH_HISTORY = "search_history_json_v1"
    private const val KEY_STATS_JSON = "listening_stats_json_v1"

    data class ListeningStatsSummary(
        val totalPlays: Int,
        val totalMinutes: Int,
        val topArtists: List<Pair<String, Int>>,
        val topTracks: List<Pair<String, Int>>
    )

    private var loaded = false
    private val _playlists = MutableStateFlow<List<MusicUserPlaylist>>(emptyList())
    val playlists: StateFlow<List<MusicUserPlaylist>> = _playlists.asStateFlow()

    private val _followedArtists = MutableStateFlow<List<MusicArtist>>(emptyList())
    val followedArtists: StateFlow<List<MusicArtist>> = _followedArtists.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _playlists.value = parsePlaylists(p.getString(KEY_PLAYLISTS, null))
        _followedArtists.value = parseArtists(p.getString(KEY_FOLLOWED_ARTISTS, null))
        _searchHistory.value = parseHistory(p.getString(KEY_SEARCH_HISTORY, null))
    }

    fun getPlaylists(context: Context): List<MusicUserPlaylist> {
        ensureLoaded(context)
        return _playlists.value
    }

    fun createPlaylist(context: Context, name: String, seedTrack: MusicTrack? = null): MusicUserPlaylist {
        ensureLoaded(context)
        val clean = name.trim().ifBlank { "My Playlist" }
        val pl = MusicUserPlaylist(
            id = "pl_${System.currentTimeMillis()}",
            name = clean,
            tracks = listOfNotNull(seedTrack),
            updatedAtMs = System.currentTimeMillis()
        )
        val updated = listOf(pl) + _playlists.value
        _playlists.value = updated
        savePlaylists(context, updated)
        return pl
    }

    fun renamePlaylist(context: Context, playlistId: String, newName: String) {
        ensureLoaded(context)
        val clean = newName.trim()
        if (clean.isBlank()) return
        val updated = _playlists.value.map {
            if (it.id == playlistId) it.copy(name = clean, updatedAtMs = System.currentTimeMillis()) else it
        }
        _playlists.value = updated
        savePlaylists(context, updated)
    }

    fun deletePlaylist(context: Context, playlistId: String) {
        ensureLoaded(context)
        val updated = _playlists.value.filterNot { it.id == playlistId }
        _playlists.value = updated
        savePlaylists(context, updated)
    }

    fun addTrackToPlaylist(context: Context, playlistId: String, track: MusicTrack): Boolean {
        ensureLoaded(context)
        var added = false
        val updated = _playlists.value.map { pl ->
            if (pl.id == playlistId) {
                if (pl.tracks.any { it.id == track.id }) {
                    pl
                } else {
                    added = true
                    pl.copy(tracks = pl.tracks + track, updatedAtMs = System.currentTimeMillis())
                }
            } else pl
        }
        if (added) {
            _playlists.value = updated
            savePlaylists(context, updated)
        }
        return added
    }

    fun removeTrackFromPlaylist(context: Context, playlistId: String, trackId: String) {
        ensureLoaded(context)
        val updated = _playlists.value.map { pl ->
            if (pl.id == playlistId) {
                pl.copy(tracks = pl.tracks.filterNot { it.id == trackId }, updatedAtMs = System.currentTimeMillis())
            } else pl
        }
        _playlists.value = updated
        savePlaylists(context, updated)
    }

    fun moveTrackInPlaylist(context: Context, playlistId: String, fromIdx: Int, toIdx: Int) {
        ensureLoaded(context)
        val updated = _playlists.value.map { pl ->
            if (pl.id == playlistId && fromIdx in pl.tracks.indices && toIdx in pl.tracks.indices && fromIdx != toIdx) {
                val list = pl.tracks.toMutableList()
                val item = list.removeAt(fromIdx)
                list.add(toIdx, item)
                pl.copy(tracks = list, updatedAtMs = System.currentTimeMillis())
            } else pl
        }
        _playlists.value = updated
        savePlaylists(context, updated)
    }

    fun toggleFollowArtist(context: Context, artist: MusicArtist): Boolean {
        ensureLoaded(context)
        val current = _followedArtists.value
        val exists = current.any { it.id == artist.id || it.name.equals(artist.name, true) }
        val updated = if (exists) {
            current.filterNot { it.id == artist.id || it.name.equals(artist.name, true) }
        } else {
            listOf(artist) + current
        }
        _followedArtists.value = updated
        saveArtists(context, updated)
        return !exists
    }

    fun isArtistFollowed(context: Context, artistId: String, artistName: String): Boolean {
        ensureLoaded(context)
        return _followedArtists.value.any {
            (artistId.isNotBlank() && it.id == artistId) ||
                (artistName.isNotBlank() && it.name.equals(artistName, true))
        }
    }

    fun addSearchQuery(context: Context, query: String) {
        ensureLoaded(context)
        val q = query.trim()
        if (q.length < 2) return
        val updated = (listOf(q) + _searchHistory.value.filterNot { it.equals(q, ignoreCase = true) }).take(15)
        _searchHistory.value = updated
        saveHistory(context, updated)
    }

    fun removeSearchQuery(context: Context, query: String) {
        ensureLoaded(context)
        val updated = _searchHistory.value.filterNot { it.equals(query, ignoreCase = true) }
        _searchHistory.value = updated
        saveHistory(context, updated)
    }

    fun clearSearchHistory(context: Context) {
        ensureLoaded(context)
        _searchHistory.value = emptyList()
        saveHistory(context, emptyList())
    }

    private fun savePlaylists(context: Context, list: List<MusicUserPlaylist>) {
        val arr = JSONArray()
        for (pl in list) {
            arr.put(JSONObject().apply {
                put("id", pl.id)
                put("name", pl.name)
                put("updated", pl.updatedAtMs)
                val tArr = JSONArray()
                for (t in pl.tracks) tArr.put(trackToJson(t))
                put("tracks", tArr)
            })
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
    }

    private fun parsePlaylists(raw: String?): List<MusicUserPlaylist> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<MusicUserPlaylist>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val name = o.optString("name")
                if (id.isBlank() || name.isBlank()) continue
                val tArr = o.optJSONArray("tracks") ?: JSONArray()
                val tracks = mutableListOf<MusicTrack>()
                for (j in 0 until tArr.length()) {
                    tArr.optJSONObject(j)?.let { jsonToTrack(it) }?.let { tracks.add(it) }
                }
                out.add(MusicUserPlaylist(id, name, tracks, o.optLong("updated", System.currentTimeMillis())))
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun saveArtists(context: Context, list: List<MusicArtist>) {
        val arr = JSONArray()
        for (a in list) {
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("name", a.name)
                put("img", a.imageUrl)
            })
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_FOLLOWED_ARTISTS, arr.toString()).apply()
    }

    private fun parseArtists(raw: String?): List<MusicArtist> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<MusicArtist>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val name = o.optString("name")
                if (name.isNotBlank()) out.add(MusicArtist(id, name, o.optString("img")))
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun saveHistory(context: Context, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SEARCH_HISTORY, arr.toString()).apply()
    }

    private fun parseHistory(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotBlank()) out.add(s)
            }
            out
        }.getOrDefault(emptyList())
    }

    fun recordPlay(context: Context, track: MusicTrack) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val root = runCatching { JSONObject(prefs.getString(KEY_STATS_JSON, "").orEmpty()) }.getOrElse { JSONObject() }
            val totalPlays = root.optInt("plays", 0) + 1
            val totalSec = root.optLong("sec", 0L) + track.durationSec.coerceAtLeast(180).toLong()
            root.put("plays", totalPlays)
            root.put("sec", totalSec)

            val artistKey = track.artist.substringBefore(",").trim()
                .takeIf { it.isNotBlank() && !it.equals("Unknown", true) && !it.equals("Spotify Artist", true) }
            if (artistKey != null) {
                val aMap = root.optJSONObject("artists") ?: JSONObject()
                aMap.put(artistKey, aMap.optInt(artistKey, 0) + 1)
                root.put("artists", aMap)
            }
            val trackKey = "${track.title} — ${artistKey ?: track.artist}"
            val tMap = root.optJSONObject("tracks") ?: JSONObject()
            tMap.put(trackKey, tMap.optInt(trackKey, 0) + 1)
            root.put("tracks", tMap)
            prefs.edit().putString(KEY_STATS_JSON, root.toString()).apply()
        }
    }

    fun getListeningStats(context: Context): ListeningStatsSummary {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching { JSONObject(prefs.getString(KEY_STATS_JSON, "").orEmpty()) }.getOrElse { JSONObject() }
        val totalPlays = root.optInt("plays", 0)
        val totalMins = (root.optLong("sec", 0L) / 60L).toInt()
        fun topFromObj(obj: JSONObject?): List<Pair<String, Int>> {
            if (obj == null) return emptyList()
            val list = mutableListOf<Pair<String, Int>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                list.add(k to obj.optInt(k, 0))
            }
            return list.sortedByDescending { it.second }.take(6)
        }
        return ListeningStatsSummary(
            totalPlays = totalPlays,
            totalMinutes = totalMins,
            topArtists = topFromObj(root.optJSONObject("artists")),
            topTracks = topFromObj(root.optJSONObject("tracks"))
        )
    }

    private fun trackToJson(t: MusicTrack): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("title", t.title)
        put("artist", t.artist)
        put("album", t.album)
        put("dur", t.durationSec)
        put("year", t.year)
        put("lang", t.language)
        put("img", t.imageUrl)
        put("enc", t.encryptedMediaUrl)
        put("u320", t.streamUrl320)
        put("u160", t.streamUrl160)
        put("u96", t.streamUrl96)
        put("lyr", t.hasLyrics)
        put("perma", t.permaUrl)
        put("local", t.localUri)
        put("yt", t.youtubeUrl)
        put("stag", t.sourceTag)
        put("kbps", t.bitrateKbps)
    }

    private fun jsonToTrack(o: JSONObject): MusicTrack = MusicTrack(
        id = o.optString("id"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        album = o.optString("album"),
        durationSec = o.optInt("dur", 0),
        year = o.optString("year"),
        language = o.optString("lang"),
        imageUrl = o.optString("img"),
        encryptedMediaUrl = o.optString("enc"),
        streamUrl320 = o.optString("u320"),
        streamUrl160 = o.optString("u160"),
        streamUrl96 = o.optString("u96"),
        hasLyrics = o.optBoolean("lyr", false),
        permaUrl = o.optString("perma"),
        localUri = o.optString("local"),
        youtubeUrl = o.optString("yt"),
        sourceTag = o.optString("stag", "320kbps"),
        bitrateKbps = o.optInt("kbps", 320)
    )
}
