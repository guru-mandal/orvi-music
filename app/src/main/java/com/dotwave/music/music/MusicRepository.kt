package com.dotwave.music.music

import android.util.Base64
import com.dotwave.music.utils.NetClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object MusicRepository {

    private const val SAAVN_BASE = "https://www.jiosaavn.com/api.php"
    private const val AUDIUS_BASE = "https://api.audius.co"
    private const val APPLE_RSS_IN_SONGS = "https://rss.applemarketingtools.com/api/v2/in/music/most-played/25/songs.json"
    private const val APPLE_RSS_US_SONGS = "https://rss.applemarketingtools.com/api/v2/us/music/most-played/25/songs.json"
    private const val APPLE_RSS_IN_ALBUMS = "https://rss.applemarketingtools.com/api/v2/in/music/most-played/15/albums.json"
    private const val ITUNES_SEARCH_BASE = "https://itunes.apple.com/search"
    private const val ITUNES_LOOKUP_BASE = "https://itunes.apple.com/lookup"
    private const val DES_KEY = "38346591"

    private val searchCache = ConcurrentHashMap<String, List<MusicTrack>>()
    private val lyricsCache = ConcurrentHashMap<String, LyricsData>()
    private val resolvedTrackCache = ConcurrentHashMap<String, Pair<Long, MusicTrack>>()
    private const val RESOLVED_CACHE_TTL_MS = 20 * 60 * 1000L
    @Volatile
    private var cachedHomeFeed: MusicHomeFeed? = null
    @Volatile
    private var cachedArtists: List<MusicArtist> = emptyList()
    @Volatile
    private var cachedMusicVideos: List<MusicTrack> = emptyList()

    suspend fun fetchMusicVideos(query: String = "Top Official Music Videos India 2026", forceRefresh: Boolean = false): List<MusicTrack> = withContext(Dispatchers.IO) {
        if (!forceRefresh && query == "Top Official Music Videos India 2026" && cachedMusicVideos.isNotEmpty()) {
            return@withContext cachedMusicVideos
        }
        val list = runCatching { YouTubeNewPipeSource.searchMusicVideos(query, 14) }.getOrDefault(emptyList())
        if (query == "Top Official Music Videos India 2026" && list.isNotEmpty()) {
            cachedMusicVideos = list
        }
        list
    }

    fun clearTransientCaches() {
        searchCache.clear()
        lyricsCache.clear()
        resolvedTrackCache.clear()
        SpotifySource.clearCache()
        cachedHomeFeed = null
        cachedMusicVideos = emptyList()
    }

    fun getCachedResolvedTrack(trackId: String): MusicTrack? {
        val hit = resolvedTrackCache[trackId] ?: return null
        if (System.currentTimeMillis() - hit.first > RESOLVED_CACHE_TTL_MS) {
            resolvedTrackCache.remove(trackId)
            return null
        }
        return hit.second
    }

    private val featuredArtistNames = listOf(
        "Arijit Singh",
        "Diljit Dosanjh",
        "Shreya Ghoshal",
        "Pritam",
        "Karan Aujla",
        "A.R. Rahman",
        "AP Dhillon",
        "Anuv Jain",
        "Vishal-Shekhar",
        "Atif Aslam",
        "Yo Yo Honey Singh",
        "Badshah",
        "Jubin Nautiyal",
        "Sonu Nigam",
        "Sidhu Moose Wala",
        "Darshan Raval",
        "Sunidhi Chauhan",
        "Neha Kakkar",
        "King",
        "Shubh",
        "The Weeknd",
        "Taylor Swift",
        "Ed Sheeran",
        "Alan Walker"
    )

    suspend fun fetchPopularArtists(): List<MusicArtist> = withContext(Dispatchers.IO) {
        if (cachedArtists.isNotEmpty() && cachedArtists.size >= 18) return@withContext cachedArtists
        val artists = coroutineScope {
            featuredArtistNames.map { name ->
                async {
                    val primary = runCatching {
                        val url = "$SAAVN_BASE?__call=search.getArtistResults&_format=json&_marker=0&api_version=4&ctx=web6dot0&q=${enc(name)}&n=1&p=1"
                        val raw = getJsonString(url) ?: return@runCatching null
                        val arr = JSONObject(raw).optJSONArray("results") ?: return@runCatching null
                        val obj = arr.optJSONObject(0) ?: return@runCatching null
                        val id = obj.optString("id", "").trim()
                        val aName = decodeEntities(obj.optString("name", name)).trim().ifBlank { name }
                        val rawImg = obj.optString("image", "")
                        val img = if (rawImg.contains("default", true)) "" else highResImage(rawImg)
                        MusicArtist(id = id.ifBlank { name }, name = aName, imageUrl = img)
                    }.getOrNull() ?: MusicArtist(id = name, name = name, imageUrl = "")

                    if (primary.imageUrl.isNotBlank()) {
                        primary
                    } else {
                        val fallbackImg = runCatching {
                            searchTracksInternal(name, 2).firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl
                                ?: searchAppleCatalogInternal(name, 2).firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl
                        }.getOrNull().orEmpty()
                        primary.copy(imageUrl = fallbackImg)
                    }
                }
            }.map { it.await() }
        }.filter { it.name.isNotBlank() }
        if (artists.count { it.imageUrl.isNotBlank() } >= 12) cachedArtists = artists
        artists
    }

    suspend fun fetchArtistTopSongs(artist: MusicArtist): List<MusicTrack> = withContext(Dispatchers.IO) {
        val byId = if (artist.id.all { it.isDigit() } && artist.id.isNotBlank()) {
            runCatching {
                val url = "$SAAVN_BASE?__call=artist.getArtistPageDetails&_format=json&_marker=0&api_version=4&ctx=web6dot0&artistId=${enc(artist.id)}&n_song=24"
                val raw = getJsonString(url) ?: return@runCatching emptyList<MusicTrack>()
                val topSongs = JSONObject(raw).optJSONArray("topSongs") ?: return@runCatching emptyList<MusicTrack>()
                parseSongsArray(topSongs)
            }.getOrDefault(emptyList())
        } else emptyList()
        if (byId.isNotEmpty()) return@withContext byId
        searchTracks(artist.name, limit = 20, filter = MusicSourceFilter.ALL)
    }

    suspend fun searchArtists(query: String, limit: Int = 8): List<MusicArtist> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        runCatching {
            val url = "$SAAVN_BASE?__call=search.getArtistResults&_format=json&_marker=0&api_version=4&ctx=web6dot0&q=${enc(clean)}&n=$limit&p=1"
            val raw = getJsonString(url) ?: return@runCatching emptyList<MusicArtist>()
            val arr = JSONObject(raw).optJSONArray("results") ?: return@runCatching emptyList<MusicArtist>()
            val out = mutableListOf<MusicArtist>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "").trim()
                val name = decodeEntities(o.optString("name", "")).trim()
                val rawImg = o.optString("image", "")
                val img = if (rawImg.contains("default", true)) "" else highResImage(rawImg)
                if (name.isNotBlank()) {
                    out.add(MusicArtist(id = id.ifBlank { name }, name = name, imageUrl = img))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    suspend fun fetchArtistProfile(artist: MusicArtist): MusicArtistProfile = withContext(Dispatchers.IO) {
        coroutineScope {
            val wikiDef = async { runCatching { SongDnaHelper.fetchArtistBio(artist.name) }.getOrNull() }
            val resolvedArtist = if (artist.id.all { it.isDigit() } && artist.id.isNotBlank()) {
                artist
            } else {
                searchArtists(artist.name, 1).firstOrNull()?.let { found ->
                    found.copy(imageUrl = found.imageUrl.ifBlank { artist.imageUrl })
                } ?: artist
            }

            var heroImg = resolvedArtist.imageUrl
            var followersText = "Verified Artist"
            var jioBio = ""
            var topSongs = emptyList<MusicTrack>()
            var albums = emptyList<MusicCollection>()
            var playlists = emptyList<MusicCollection>()
            val similarArtists = mutableListOf<MusicArtist>()

            if (resolvedArtist.id.all { it.isDigit() } && resolvedArtist.id.isNotBlank()) {
                runCatching {
                    val url = "$SAAVN_BASE?__call=artist.getArtistPageDetails&_format=json&_marker=0&api_version=4&ctx=web6dot0&artistId=${enc(resolvedArtist.id)}&n_song=30&n_album=15"
                    val raw = getJsonString(url) ?: return@runCatching
                    val root = JSONObject(raw)
                    val rawImg = root.optString("image", "")
                    if (rawImg.isNotBlank() && !rawImg.contains("default", true)) {
                        heroImg = highResImage(rawImg)
                    }
                    val fans = root.optString("fan_count", "").trim().toLongOrNull() ?: 0L
                    val followerCnt = root.optString("follower_count", "").trim().toLongOrNull() ?: fans
                    if (followerCnt > 0L) {
                        followersText = when {
                            followerCnt >= 1_000_000 -> String.format("%.1fM Fans • Verified Artist", followerCnt / 1_000_000.0)
                            followerCnt >= 1_000 -> "${followerCnt / 1_000}K Fans • Verified Artist"
                            else -> "$followerCnt Fans • Verified Artist"
                        }
                    }
                    jioBio = decodeEntities(optCleanString(root, "bio")).replace(Regex("""<[^>]+>"""), " ").trim()
                    root.optJSONArray("topSongs")?.let { topSongs = parseSongsArray(it) }
                    root.optJSONArray("topAlbums")?.let { albums = parseCollections(it, "album") }
                    root.optJSONArray("dedicated_artist_playlist")?.let { playlists = parseCollections(it, "playlist") }
                    if (playlists.isEmpty()) {
                        root.optJSONArray("featured_artist_playlist")?.let { playlists = parseCollections(it, "playlist") }
                    }
                    val simArr = root.optJSONArray("similarArtists")
                    if (simArr != null) {
                        for (i in 0 until minOf(simArr.length(), 14)) {
                            val sa = simArr.optJSONObject(i) ?: continue
                            val sId = sa.optString("id", "").trim()
                            val sName = decodeEntities(sa.optString("name", "")).trim()
                            val sImgRaw = sa.optString("image_url", sa.optString("image", ""))
                            val sImg = if (sImgRaw.contains("default", true)) "" else highResImage(sImgRaw)
                            if (sName.isNotBlank()) {
                                similarArtists.add(MusicArtist(id = sId.ifBlank { sName }, name = sName, imageUrl = sImg))
                            }
                        }
                    }
                }
            }

            if (topSongs.isEmpty()) {
                topSongs = searchTracks(artist.name, limit = 24, filter = MusicSourceFilter.ALL)
            }
            if (heroImg.isBlank()) {
                heroImg = topSongs.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl.orEmpty()
            }

            val wiki = wikiDef.await()
            if (heroImg.isBlank() && wiki != null && wiki.thumbnailUrl.isNotBlank()) {
                heroImg = wiki.thumbnailUrl
            }
            val finalBio = wiki?.extract?.ifBlank { jioBio } ?: jioBio

            MusicArtistProfile(
                artist = resolvedArtist.copy(imageUrl = heroImg),
                followersLabel = followersText,
                bio = finalBio,
                topSongs = topSongs,
                albums = albums,
                playlists = playlists,
                similarArtists = similarArtists
            )
        }
    }

    suspend fun fetchHomeFeed(forceRefresh: Boolean = false): MusicHomeFeed = withContext(Dispatchers.IO) {
        cachedHomeFeed?.let { if (!forceRefresh && it.trendingTracks.isNotEmpty()) return@withContext it }

        coroutineScope {
            val jioDef = async {
                val url = "$SAAVN_BASE?__call=content.getHomepageData&_format=json&_marker=0&api_version=4&ctx=web6dot0"
                val raw = getJsonString(url)
                raw?.let { runCatching { JSONObject(it) }.getOrNull() }
            }
            val appleSongsDef = async { runCatching { fetchAppleMusicChartsInternal("in", 25) }.getOrDefault(emptyList()) }
            val appleAlbumsDef = async { runCatching { fetchAppleMusicAlbumsInternal("in", 15) }.getOrDefault(emptyList()) }
            val audiusDef = async { runCatching { fetchAudiusTrendingInternal(16) }.getOrDefault(emptyList()) }
            val spotifyDef = async { runCatching { SpotifySource.fetchEditorialHome() }.getOrDefault(emptyList<MusicCollection>() to emptyList()) }

            val root = jioDef.await()
            val charts = parseCollections(root?.optJSONArray("charts"), "playlist")
            val playlists = parseCollections(root?.optJSONArray("featured_playlists"), "playlist")
            val albumsArr = root?.optJSONArray("new_albums")
            val newAlbums = parseCollections(albumsArr, "album")
            val inlineSongs = parseInlineSongs(albumsArr)

            val trendingTracks = mutableListOf<MusicTrack>()
            val firstChart = charts.firstOrNull()
            if (firstChart != null) {
                trendingTracks.addAll(fetchCollectionTracksInternal(firstChart.id, "playlist"))
            }
            if (trendingTracks.isEmpty()) {
                trendingTracks.addAll(inlineSongs)
            }
            if (trendingTracks.isEmpty()) {
                trendingTracks.addAll(searchTracksInternal("Bollywood Trending Hits"))
            }

            val appleTracks = appleSongsDef.await()
            val appleAlbums = appleAlbumsDef.await()
            val audiusTracks = audiusDef.await()
            val (spotifyPlaylists, rawSpotifyTracks) = spotifyDef.await()
            val editorial = buildEditorialPlaylists(appleTracks, playlists)
            val ytPlaylists = buildYouTubePlaylists(appleTracks, playlists)
            val spotifyTracks = if (rawSpotifyTracks.isNotEmpty()) {
                rawSpotifyTracks
            } else {
                appleTracks.ifEmpty { trendingTracks }.take(20).map { it.copy(sourceTag = "Spotify • 320k") }
            }

            val feed = MusicHomeFeed(
                charts = charts,
                playlists = (editorial + playlists).distinctBy { it.id },
                newAlbums = (appleAlbums + newAlbums).distinctBy { it.id },
                trendingTracks = trendingTracks,
                appleChartsTracks = appleTracks,
                appleAlbums = appleAlbums,
                curatedPlaylists = editorial,
                audiusTrending = audiusTracks,
                spotifyPlaylists = spotifyPlaylists,
                spotifyTracks = spotifyTracks,
                youtubePlaylists = ytPlaylists
            )
            if (trendingTracks.isNotEmpty() || appleTracks.isNotEmpty()) {
                cachedHomeFeed = feed
            }
            feed
        }
    }

    suspend fun searchTracks(
        query: String,
        limit: Int = 24,
        filter: MusicSourceFilter = MusicSourceFilter.ALL
    ): List<MusicTrack> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        val key = "${filter.name}:${clean.lowercase()}:$limit"
        searchCache[key]?.let { if (it.isNotEmpty()) return@withContext it }

        val res: List<MusicTrack> = when (filter) {
            MusicSourceFilter.APPLE_MUSIC -> searchAppleCatalogInternal(clean, limit)
            MusicSourceFilter.YOUTUBE -> YouTubeNewPipeSource.searchSongs(clean, limit)
            MusicSourceFilter.JIOSAAVN -> searchTracksInternal(clean, limit)
            MusicSourceFilter.AUDIUS -> searchAudiusTracksInternal(clean, limit)
            MusicSourceFilter.SPOTIFY -> coroutineScope {
                SpotifySource.extractSpotifyPlaylistId(clean)?.let { plId ->
                    val (_, plTracks) = SpotifySource.fetchPlaylistTracks(plId)
                    if (plTracks.isNotEmpty()) return@coroutineScope plTracks.take(limit)
                }
                SpotifySource.extractSpotifyTrackId(clean)?.let { trId ->
                    SpotifySource.fetchTrackById(trId)?.let { return@coroutineScope listOf(it) }
                }
                val searchTerm = if (clean.startsWith("http", true) || clean.startsWith("spotify:", true)) {
                    "Top Hits India"
                } else {
                    clean
                }
                val cachedSp = SpotifySource.searchCachedPlaylists(searchTerm, limit)
                val jioDef = async { runCatching { searchTracksInternal(searchTerm, limit / 2 + 4) }.getOrDefault(emptyList()) }
                val amDef = async { runCatching { searchAppleCatalogInternal(searchTerm, limit / 2 + 2) }.getOrDefault(emptyList()) }
                val extra = (jioDef.await() + amDef.await())
                    .distinctBy { it.title.lowercase() }
                    .map { tr ->
                        if (tr.sourceTag.contains("Apple", true)) tr.copy(sourceTag = "Spotify Catalog")
                        else tr.copy(sourceTag = "Spotify • 320k")
                    }
                (cachedSp + extra).distinctBy { "${it.title.lowercase()}|${it.artist.substringBefore(",").lowercase()}" }.take(limit)
            }
            MusicSourceFilter.AMAZON -> coroutineScope {
                val amzDef = async { runCatching { searchAppleCatalogInternal(clean, limit / 2 + 4) }.getOrDefault(emptyList()) }
                val jioDef = async { runCatching { searchTracksInternal(clean, limit / 2 + 4) }.getOrDefault(emptyList()) }
                (jioDef.await() + amzDef.await()).distinctBy { it.title.lowercase() }.take(limit)
                    .map { it.copy(sourceTag = "Amazon HD") }
            }
            MusicSourceFilter.ALL -> coroutineScope {
                val jioDef = async { runCatching { searchTracksInternal(clean, limit / 2 + 4) }.getOrDefault(emptyList()) }
                val ytDef = async { runCatching { YouTubeNewPipeSource.searchSongs(clean, limit / 3 + 3) }.getOrDefault(emptyList()) }
                val auDef = async { runCatching { searchAudiusTracksInternal(clean, 6) }.getOrDefault(emptyList()) }
                val jioList = jioDef.await()
                val ytList = ytDef.await()
                val auList = auDef.await()
                val merged = mutableListOf<MusicTrack>()
                val maxN = maxOf(jioList.size, ytList.size, auList.size)
                for (i in 0 until maxN) {
                    if (i < jioList.size) merged.add(jioList[i])
                    if (i < ytList.size) merged.add(ytList[i])
                    if (i < auList.size) merged.add(auList[i])
                }
                merged.take(limit)
            }
        }
        if (res.isNotEmpty()) searchCache[key] = res
        res
    }

    suspend fun fetchCollectionTracks(id: String, type: String): List<MusicTrack> = withContext(Dispatchers.IO) {
        fetchCollectionTracksInternal(id, type)
    }

    suspend fun resolveStreamUrlsIfNeeded(track: MusicTrack): MusicTrack = withContext(Dispatchers.IO) {
        if (track.bestPlayableUrl().isNotBlank()) return@withContext track
        getCachedResolvedTrack(track.id)?.let { cached ->
            if (cached.bestPlayableUrl().isNotBlank()) return@withContext cached
        }
        val resolved: MusicTrack = when {
            track.youtubeUrl.isNotBlank() -> {
                val ytResolved = YouTubeNewPipeSource.resolveAudioStreams(track.youtubeUrl)
                if (ytResolved != null) {
                    track.copy(
                        streamUrl320 = ytResolved.highUrl,
                        streamUrl160 = ytResolved.medUrl,
                        streamUrl96 = ytResolved.lowUrl,
                        bitrateKbps = ytResolved.highBitrate,
                        sourceTag = "YT ${ytResolved.highBitrate}k"
                    )
                } else {
                    searchJioSaavnMatch(track.title, track.artist) ?: track
                }
            }
            track.id.startsWith("sp_") || track.id.startsWith("am_") || track.sourceTag.contains("Apple", true) || track.sourceTag.contains("Spotify", true) -> {
                val isSp = track.id.startsWith("sp_") || track.sourceTag.contains("Spotify", true)
                val spArt = if (track.id.startsWith("sp_") && track.imageUrl.isBlank()) {
                    SpotifySource.fetchTrackArtworkFast(track.id.removePrefix("sp_"))
                } else ""
                val saavnMatch = searchJioSaavnMatch(track.title, track.artist)
                if (saavnMatch != null && saavnMatch.bestPlayableUrl().isNotBlank()) {
                    track.copy(
                        imageUrl = spArt.ifBlank { saavnMatch.imageUrl.ifBlank { track.imageUrl } },
                        streamUrl320 = saavnMatch.streamUrl320,
                        streamUrl160 = saavnMatch.streamUrl160,
                        streamUrl96 = saavnMatch.streamUrl96,
                        encryptedMediaUrl = saavnMatch.encryptedMediaUrl,
                        durationSec = if (track.durationSec > 0) track.durationSec else saavnMatch.durationSec,
                        sourceTag = if (isSp) "Spotify • 320k" else "Apple HD 320k",
                        bitrateKbps = 320
                    )
                } else {
                    val yt = runCatching { YouTubeNewPipeSource.searchSongs("${track.title} ${track.artist}", 3) }
                        .getOrDefault(emptyList())
                        .firstOrNull()
                    val resolvedYt = yt?.let { YouTubeNewPipeSource.resolveAudioStreams(it.youtubeUrl) }
                    if (yt != null && resolvedYt != null) {
                        track.copy(
                            imageUrl = spArt.ifBlank { track.imageUrl.ifBlank { yt.imageUrl } },
                            youtubeUrl = yt.youtubeUrl,
                            streamUrl320 = resolvedYt.highUrl,
                            streamUrl160 = resolvedYt.medUrl,
                            streamUrl96 = resolvedYt.lowUrl,
                            bitrateKbps = resolvedYt.highBitrate,
                            sourceTag = if (isSp) "Spotify • YT Audio" else "YT ${resolvedYt.highBitrate}k"
                        )
                    } else {
                        track
                    }
                }
            }
            else -> {
                val url = "$SAAVN_BASE?__call=song.getDetails&_format=json&_marker=0&api_version=4&ctx=web6dot0&pids=${URLEncoder.encode(track.id, "UTF-8")}"
                val raw = getJsonString(url)
                val obj = raw?.let { runCatching { JSONObject(it) }.getOrNull()?.optJSONArray("songs")?.optJSONObject(0) }
                obj?.let { parseSongObject(it) } ?: track
            }
        }
        if (resolved.bestPlayableUrl().isNotBlank()) {
            resolvedTrackCache[track.id] = System.currentTimeMillis() to resolved
        }
        resolved
    }

    suspend fun searchJioSaavnMatch(title: String, artist: String): MusicTrack? = withContext(Dispatchers.IO) {
        val cleanTitle = title
            .substringBefore("|")
            .substringBefore(" - Official")
            .replace(Regex("""\([^)]*\)|\[[^\]]*\]|#\w+"""), " ")
            .replace(Regex("""(?i)\b(official|video|lyrical|lyrics|full song|audio|hd|4k)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val mainArtist = artist
            .replace(Regex("""(?i)\b(topic|vevo|official)\b"""), "")
            .split(",", "&", "|")
            .firstOrNull()
            .orEmpty()
            .trim()
        val withArtist = "$cleanTitle $mainArtist".trim()
        if (withArtist.isNotBlank()) {
            val res = runCatching { searchTracksInternal(withArtist, 5) }.getOrDefault(emptyList())
            res.firstOrNull { it.bestPlayableUrl().isNotBlank() }?.let { return@withContext it }
        }
        if (cleanTitle.isNotBlank() && cleanTitle != withArtist) {
            val res = runCatching { searchTracksInternal(cleanTitle, 5) }.getOrDefault(emptyList())
            res.firstOrNull { it.bestPlayableUrl().isNotBlank() }?.let { return@withContext it }
        }
        null
    }

    suspend fun fetchLyrics(track: MusicTrack): LyricsData = withContext(Dispatchers.IO) {
        val cacheKey = "${track.id}:${track.title}"
        lyricsCache[cacheKey]?.let { return@withContext it }

        val cleanTitle = cleanTrackTitleForLyrics(track.title)
        val primaryArtist = cleanArtistForLyrics(track.artist)
        val targetDurSec = track.durationSec

        fun isBetterLyricsCandidate(cur: LyricsData, cand: LyricsData): Boolean {
            if (cur.syncedLines.isEmpty() && cand.syncedLines.isNotEmpty()) return true
            if (cur.syncedLines.isEmpty() && cur.plainLyrics.isBlank() && cand.plainLyrics.isNotBlank()) return true
            return false
        }

        // 1) Primary synced source: LRCLIB exact + structured search + loose query + title-only fallback
        var result = parseLrcLibResponse(
            getJsonString("https://lrclib.net/api/get?track_name=${enc(cleanTitle)}&artist_name=${enc(primaryArtist)}")
        )

        if (result.syncedLines.isEmpty()) {
            val queries = buildList {
                if (primaryArtist.isNotBlank()) {
                    add("https://lrclib.net/api/search?track_name=${enc(cleanTitle)}&artist_name=${enc(primaryArtist)}")
                    add("https://lrclib.net/api/search?q=${enc("$cleanTitle $primaryArtist")}")
                }
                add("https://lrclib.net/api/search?q=${enc(cleanTitle)}")
            }
            for (searchUrl in queries) {
                if (result.syncedLines.isNotEmpty()) break
                val arrStr = getJsonString(searchUrl) ?: continue
                val arr = runCatching { JSONArray(arrStr) }.getOrNull() ?: continue
                if (arr.length() == 0) continue
                var bestSynced = LyricsData()
                var bestDurDiff = Int.MAX_VALUE
                var bestPlain = LyricsData()
                val scanCount = arr.length().coerceAtMost(10)
                for (i in 0 until scanCount) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val candidate = parseLrcLibObject(obj)
                    val d = obj.optInt("duration", 0)
                    val diff = if (targetDurSec > 0 && d > 0) kotlin.math.abs(d - targetDurSec) else 0
                    if (candidate.syncedLines.isNotEmpty()) {
                        if (bestSynced.syncedLines.isEmpty() || diff < bestDurDiff) {
                            bestSynced = candidate
                            bestDurDiff = diff
                        }
                    } else if (bestPlain.plainLyrics.isBlank() && candidate.plainLyrics.isNotBlank()) {
                        bestPlain = candidate
                    }
                }
                val pick = if (bestSynced.syncedLines.isNotEmpty()) bestSynced else bestPlain
                if (isBetterLyricsCandidate(result, pick)) {
                    result = pick
                }
            }
        }

        // 2) SimpMusicLyrics API (when videoId is known, mirrors Echo-Music's simpmusic module)
        val ytVid = Regex("""(?:v=|youtu\.be/|shorts/)([A-Za-z0-9_-]{11})""").find(track.youtubeUrl)?.groupValues?.getOrNull(1)
            ?: track.id.takeIf { it.startsWith("yt_") }?.removePrefix("yt_").orEmpty()
        if (result.syncedLines.isEmpty() && ytVid.length == 11) {
            fetchSimpMusicLyrics(ytVid, targetDurSec)?.let { simp ->
                if (isBetterLyricsCandidate(result, simp)) {
                    result = simp
                }
            }
        }

        // 3) BetterLyrics TTML provider (Echo-Music betterlyrics module: lyrics-api.boidu.dev)
        if (result.syncedLines.isEmpty()) {
            fetchBetterLyrics(cleanTitle, primaryArtist, targetDurSec, track.album)?.let { better ->
                if (isBetterLyricsCandidate(result, better)) {
                    result = better
                }
            }
        }

        // 4) YouLyPlus multi-mirror LyricsPlus fallback (mirrors Echo-Music's youlyplus module)
        if (result.syncedLines.isEmpty()) {
            fetchYouLyPlusLyrics(cleanTitle, primaryArtist, targetDurSec)?.let { youly ->
                if (isBetterLyricsCandidate(result, youly)) {
                    result = youly
                }
            }
        }

        // 5) JioSaavn direct lyrics fallback for Indian/Saavn catalog tracks
        if (result.syncedLines.isEmpty() && result.plainLyrics.isBlank() && isJioSaavnTrackId(track.id)) {
            fetchJioSaavnLyrics(track.id)?.let { saavnLyr ->
                if (saavnLyr.plainLyrics.isNotBlank()) {
                    result = saavnLyr
                }
            }
        }

        if (result.syncedLines.isNotEmpty() || result.plainLyrics.isNotBlank()) {
            lyricsCache[cacheKey] = result
        }
        result
    }

    private fun cleanTrackTitleForLyrics(raw: String): String {
        var t = raw
            .replace(Regex("""\s*\([^)]*\)"""), " ")
            .replace(Regex("""\s*\[[^\]]*]"""), " ")
            .substringBefore("|")
            .replace(Regex("""\s*[-–]\s*(Official|Full|Lyrical|Audio|Video|Music Video|4K|HD|Lo-?fi|Slowed|Reverb).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(ft\.|feat\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (t.isBlank()) t = raw.trim()
        return t
    }

    private fun cleanArtistForLyrics(raw: String): String {
        val candidate = raw
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .split(",", "&", " x ", " X ", " feat.", " ft.")
            .firstOrNull()
            ?.trim()
            .orEmpty()
        val labelNoise = setOf(
            "t-series", "tseries", "sony music india", "sonymusicindiavevo", "zee music company",
            "yrf", "saregama music", "tips official", "speed records", "various artists",
            "unknown artist", "desi music factory", "white hill music"
        )
        return if (candidate.lowercase() in labelNoise) "" else candidate
    }

    private fun isJioSaavnTrackId(id: String): Boolean {
        return id.isNotBlank() &&
            !id.startsWith("yt_") &&
            !id.startsWith("sp_") &&
            !id.startsWith("am_") &&
            !id.startsWith("au_") &&
            !id.startsWith("local_")
    }

    private fun fetchJioSaavnLyrics(trackId: String): LyricsData? {
        val url = "$SAAVN_BASE?__call=lyrics.getLyrics&_format=json&_marker=0&api_version=4&ctx=web6dot0&lyrics_id=${enc(trackId)}"
        val raw = getJsonString(url) ?: return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val lyrHtml = optCleanString(obj, "lyrics")
        if (lyrHtml.isBlank()) return null
        val plain = decodeEntities(
            lyrHtml.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("""<[^>]+>"""), "")
        ).trim()
        return if (plain.isNotBlank()) LyricsData(plainLyrics = plain) else null
    }

    private fun optCleanString(obj: JSONObject, key: String): String {
        if (obj.isNull(key)) return ""
        val v = obj.optString(key, "").trim()
        return if (v.equals("null", ignoreCase = true)) "" else v
    }

    private fun fetchSimpMusicLyrics(videoId: String, durationSec: Int): LyricsData? {
        for (base in listOf("https://api-lyrics.simpmusic.org/v1/", "https://vivi-yt-music-server.onrender.com/v1/")) {
            val raw = getJsonString("$base${enc(videoId)}") ?: continue
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: continue
            if (!root.optBoolean("success", false)) continue
            val arr = root.optJSONArray("data") ?: continue
            var bestObj: JSONObject? = null
            var bestDiff = Int.MAX_VALUE
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val d = o.optInt("duration", 0)
                val diff = if (durationSec > 0 && d > 0) kotlin.math.abs(d - durationSec) else 0
                if (durationSec <= 0 || d <= 0 || diff <= 12) {
                    if (diff < bestDiff) {
                        bestDiff = diff
                        bestObj = o
                    }
                }
            }
            if (bestObj != null) {
                val synced = optCleanString(bestObj, "syncedLyrics")
                val plain = optCleanString(bestObj, "plainLyrics")
                val parsed = parseLrcSyncedString(synced, plain)
                if (parsed.syncedLines.isNotEmpty() || parsed.plainLyrics.isNotBlank()) return parsed
            }
        }
        return null
    }

    private fun fetchYouLyPlusLyrics(title: String, artist: String, durationSec: Int): LyricsData? {
        if (title.isBlank()) return null
        val mirrors = listOf(
            "https://lyricsplus.prjktla.my.id",
            "https://lyricsplus.atomix.one",
            "https://lyricsplus.binimum.org"
        )
        for (srv in mirrors) {
            val durParam = if (durationSec > 0) "&duration=$durationSec" else ""
            val url = "$srv/v2/lyrics/get?title=${enc(title)}&artist=${enc(artist)}$durParam"
            val raw = getJsonString(url) ?: continue
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: continue
            val synced = optCleanString(root, "syncedLyrics")
            val plain = optCleanString(root, "plainLyrics")
            if (synced.isNotBlank()) {
                val parsed = parseLrcSyncedString(synced, plain)
                if (parsed.syncedLines.isNotEmpty()) return parsed
            }
            val arr = root.optJSONArray("lyrics")
            if (arr != null && arr.length() > 0) {
                val lines = mutableListOf<SyncedLyricLine>()
                val plainSb = StringBuilder()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val txt = optCleanString(o, "text")
                    val tMs = o.optLong("time", -1L)
                    if (txt.isNotEmpty()) {
                        plainSb.appendLine(txt)
                        if (tMs >= 0L) lines.add(SyncedLyricLine(timeMs = tMs, text = txt))
                    }
                }
                if (lines.isNotEmpty() || plainSb.isNotBlank()) {
                    return LyricsData(plainLyrics = plainSb.toString().trim(), syncedLines = lines)
                }
            }
            if (plain.isNotBlank()) return LyricsData(plainLyrics = plain)
        }
        return null
    }

    private fun fetchBetterLyrics(title: String, artist: String, durationSec: Int, album: String): LyricsData? {
        if (title.isBlank()) return null
        return runCatching {
            val sb = StringBuilder("https://lyrics-api.boidu.dev/getLyrics?s=${enc(title)}&a=${enc(artist)}")
            if (durationSec > 0) sb.append("&d=$durationSec")
            if (album.isNotBlank() && !album.equals("Single", true)) sb.append("&al=${enc(album)}")
            val raw = getJsonString(sb.toString()) ?: return@runCatching null
            val ttml = JSONObject(raw).optString("ttml", "").trim()
            if (ttml.isBlank()) return@runCatching null
            parseTtmlLyrics(ttml)
        }.getOrNull()
    }

    private fun parseTtmlLyrics(ttml: String): LyricsData? {
        return runCatching {
            val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            val doc = factory.newDocumentBuilder().parse(ttml.byteInputStream())
            val pNodes = doc.getElementsByTagName("p")
            val synced = mutableListOf<SyncedLyricLine>()
            val plainSb = StringBuilder()
            fun parseClockMs(rawTime: String): Long {
                val t = rawTime.trim().removeSuffix("s")
                if (!t.contains(":")) return ((t.toDoubleOrNull() ?: 0.0) * 1000.0).toLong()
                val parts = t.split(":")
                return when (parts.size) {
                    2 -> {
                        val m = parts[0].toLongOrNull() ?: 0L
                        val s = ((parts[1].toDoubleOrNull() ?: 0.0) * 1000.0).toLong()
                        m * 60_000L + s
                    }
                    3 -> {
                        val h = parts[0].toLongOrNull() ?: 0L
                        val m = parts[1].toLongOrNull() ?: 0L
                        val s = ((parts[2].toDoubleOrNull() ?: 0.0) * 1000.0).toLong()
                        h * 3_600_000L + m * 60_000L + s
                    }
                    else -> 0L
                }
            }
            for (i in 0 until pNodes.length) {
                val p = pNodes.item(i) as? org.w3c.dom.Element ?: continue
                val begin = p.getAttribute("begin")
                if (begin.isBlank()) continue
                val timeMs = parseClockMs(begin)
                val lineText = p.textContent.orEmpty().replace(Regex("""\s+"""), " ").trim()
                if (lineText.isNotEmpty()) {
                    plainSb.appendLine(lineText)
                    synced.add(SyncedLyricLine(timeMs = timeMs, text = lineText))
                }
            }
            if (synced.isEmpty() && plainSb.isBlank()) null
            else LyricsData(plainLyrics = plainSb.toString().trim(), syncedLines = synced.sortedBy { it.timeMs })
        }.getOrNull()
    }

    private fun parseLrcLibResponse(raw: String?): LyricsData {
        if (raw.isNullOrBlank()) return LyricsData()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return LyricsData()
        return parseLrcLibObject(obj)
    }

    private fun parseLrcLibObject(obj: JSONObject?): LyricsData {
        if (obj == null) return LyricsData()
        val plain = optCleanString(obj, "plainLyrics")
        val syncedRaw = optCleanString(obj, "syncedLyrics")
        return parseLrcSyncedString(syncedRaw, plain)
    }

    private fun parseLrcSyncedString(syncedRaw: String, plainFallback: String = ""): LyricsData {
        if (syncedRaw.isBlank()) return LyricsData(plainLyrics = plainFallback)
        val tagRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
        val inlineWordTagRegex = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
        val lines = mutableListOf<SyncedLyricLine>()
        val plainBuilder = StringBuilder()
        for (rawLine in syncedRaw.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            val tags = tagRegex.findAll(trimmed).toList()
            if (tags.isEmpty()) continue
            val afterTags = trimmed.substring(tags.last().range.last + 1)
                .replace(inlineWordTagRegex, " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (afterTags.isEmpty()) continue
            for (m in tags) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracStr = m.groupValues[3]
                val msPart = when (fracStr.length) {
                    0 -> 0L
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    else -> fracStr.take(3).toLongOrNull() ?: 0L
                }
                lines.add(SyncedLyricLine(timeMs = (min * 60_000L) + (sec * 1_000L) + msPart, text = afterTags))
            }
            plainBuilder.appendLine(afterTags)
        }
        lines.sortBy { it.timeMs }
        return LyricsData(
            plainLyrics = plainFallback.ifBlank { plainBuilder.toString().trim() },
            syncedLines = lines
        )
    }

    private fun searchTracksInternal(query: String, limit: Int = 25): List<MusicTrack> {
        val url = "$SAAVN_BASE?__call=search.getResults&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=$limit&q=${enc(query)}"
        val raw = getJsonString(url) ?: return emptyList()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("results") ?: return emptyList()
        return parseSongsArray(arr)
    }

    private fun fetchCollectionTracksInternal(id: String, type: String): List<MusicTrack> {
        if (type.equals("spotify_playlist", true) || id.startsWith("sp_pl_")) {
            return SpotifySource.fetchPlaylistTracks(id).second
        }
        if (type.equals("apple_album", true) || id.startsWith("am_alb_")) {
            val cleanId = id.removePrefix("am_alb_")
            val url = "$ITUNES_LOOKUP_BASE?id=${enc(cleanId)}&entity=song"
            val raw = getJsonString(url) ?: return emptyList()
            val arr = runCatching { JSONObject(raw).optJSONArray("results") }.getOrNull() ?: return emptyList()
            return parseItunesSongs(arr)
        }
        if (type.equals("youtube_playlist", true) || id.startsWith("yt_pl_")) {
            return fetchYouTubePlaylistTracks(id)
        }
        if (type.equals("editorial", true) || id.startsWith("ed_")) {
            return fetchEditorialPlaylistTracks(id)
        }
        val call = when (type.lowercase()) {
            "album" -> "album.getDetails"
            "song" -> "song.getDetails"
            else -> "playlist.getDetails"
        }
        val param = when (type.lowercase()) {
            "album" -> "albumid=${enc(id)}"
            "song" -> "pids=${enc(id)}"
            else -> "listid=${enc(id)}"
        }
        val url = "$SAAVN_BASE?__call=$call&_format=json&_marker=0&api_version=4&ctx=web6dot0&$param"
        val raw = getJsonString(url) ?: return emptyList()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("list")
            ?: root.optJSONArray("songs")
            ?: return emptyList()
        return parseSongsArray(arr)
    }

    private fun buildEditorialPlaylists(
        appleTracks: List<MusicTrack>,
        saavnPlaylists: List<MusicCollection>
    ): List<MusicCollection> {
        val cover1 = appleTracks.getOrNull(0)?.imageUrl.orEmpty()
            .ifBlank { saavnPlaylists.getOrNull(0)?.imageUrl.orEmpty() }
        val cover2 = appleTracks.getOrNull(1)?.imageUrl.orEmpty()
            .ifBlank { saavnPlaylists.getOrNull(1)?.imageUrl.orEmpty() }
        val cover3 = appleTracks.getOrNull(2)?.imageUrl.orEmpty()
            .ifBlank { saavnPlaylists.getOrNull(2)?.imageUrl.orEmpty() }
        val cover4 = appleTracks.getOrNull(3)?.imageUrl.orEmpty()
            .ifBlank { saavnPlaylists.getOrNull(3)?.imageUrl.orEmpty() }
        val cover5 = appleTracks.getOrNull(4)?.imageUrl.orEmpty()
            .ifBlank { cover1 }
        return listOf(
            MusicCollection("ed_top_india", "Top 25: India", "Apple Music • Updated Daily", cover1, "editorial"),
            MusicCollection("ed_global_hits", "Today's Hits Global", "Apple Music • Pop & Charts", cover2, "editorial"),
            MusicCollection("ed_bollywood_now", "Bollywood Replay", "Orvi Editors • Hindi 320k", cover3, "editorial"),
            MusicCollection("ed_punjabi_fire", "Punjabi Beats Now", "Aujla, Diljit, AP & More", cover4, "editorial"),
            MusicCollection("ed_midnight_chill", "Midnight Chill & Lo-Fi", "Soft Indie, Acoustic & Soul", cover5, "editorial"),
            MusicCollection("ed_audius_hot", "Audius Rising Indie", "Independent • Lossless MP3", cover2.ifBlank { cover1 }, "editorial"),
            MusicCollection("ed_workout_boost", "Pure Workout Energy", "High Tempo Cardio Mix", cover3.ifBlank { cover1 }, "editorial")
        )
    }

    private fun fetchEditorialPlaylistTracks(id: String): List<MusicTrack> {
        return when (id) {
            "ed_top_india" -> fetchAppleMusicChartsInternal("in", 25).ifEmpty { searchTracksInternal("Top Hindi Trending", 25) }
            "ed_global_hits" -> fetchAppleMusicChartsInternal("us", 25).ifEmpty { searchTracksInternal("English Pop Hits", 25) }
            "ed_audius_hot" -> fetchAudiusTrendingInternal(25).ifEmpty { searchTracksInternal("Indie PopChill", 20) }
            "ed_bollywood_now" -> searchTracksInternal("Latest Bollywood Hits 2026", 25)
            "ed_punjabi_fire" -> searchTracksInternal("Punjabi Hit Songs", 25)
            "ed_midnight_chill" -> searchTracksInternal("Lo-Fi Chill Acoustic Hindi", 25)
            "ed_workout_boost" -> searchTracksInternal("Gym Workout Punjabi Hindi", 25)
            else -> searchTracksInternal("Top Trending Hits", 20)
        }
    }

    private fun buildYouTubePlaylists(
        appleTracks: List<MusicTrack>,
        saavnPlaylists: List<MusicCollection>
    ): List<MusicCollection> {
        fun pickCover(i: Int): String =
            appleTracks.getOrNull(i)?.imageUrl.orEmpty()
                .ifBlank { saavnPlaylists.getOrNull(i)?.imageUrl.orEmpty() }
                .ifBlank { appleTracks.firstOrNull()?.imageUrl.orEmpty() }
        return listOf(
            MusicCollection("yt_pl_trending_in", "YouTube Trending India", "Official Music & Video Hits", pickCover(0), "youtube_playlist"),
            MusicCollection("yt_pl_bollywood_vid", "Bollywood Official Mix", "YouTube Music • New Releases", pickCover(1), "youtube_playlist"),
            MusicCollection("yt_pl_punjabi_hits", "Punjabi Fire Chart", "Aujla, Diljit, Shubh & AP", pickCover(2), "youtube_playlist"),
            MusicCollection("yt_pl_phonk_bass", "Phonk & Car Bass 2026", "High-Energy Drift & Trap", pickCover(3), "youtube_playlist"),
            MusicCollection("yt_pl_lofi_night", "Midnight Lo-Fi & Slowed", "Hindi Chill Acoustic Vibes", pickCover(4), "youtube_playlist"),
            MusicCollection("yt_pl_global_pop", "Global Top 40 Mix", "English Pop & Billboard Hits", pickCover(5), "youtube_playlist"),
            MusicCollection("yt_pl_gym_pump", "Workout Beast Mode", "Punjabi & Hip-Hop Energy", pickCover(6), "youtube_playlist")
        )
    }

    private fun fetchYouTubePlaylistTracks(id: String): List<MusicTrack> {
        val query = when (id) {
            "yt_pl_trending_in" -> "Top Hindi Songs Official Audio 2026"
            "yt_pl_bollywood_vid" -> "Latest Bollywood Official Songs 2026"
            "yt_pl_punjabi_hits" -> "Latest Punjabi Hit Songs Karan Aujla Diljit"
            "yt_pl_phonk_bass" -> "Best Phonk Bass Boosted Music 2026"
            "yt_pl_lofi_night" -> "Hindi Lofi Slowed Reverb Songs Chill"
            "yt_pl_global_pop" -> "Top English Pop Hits 2026"
            "yt_pl_gym_pump" -> "High Energy Gym Workout Punjabi Rap Songs"
            else -> "Top Music Hits 2026"
        }
        return YouTubeNewPipeSource.searchSongs(query, 24)
            .ifEmpty { searchTracksInternal(query, 20) }
    }

    data class ListeningTasteProfile(
        val topArtists: List<String>,
        val topMoodLabel: String,
        val searchQuery: String
    )

    fun analyzeListeningTaste(recent: List<MusicTrack>, liked: List<MusicTrack>): ListeningTasteProfile? {
        val combined = (liked.take(12) + recent.take(18))
        if (combined.isEmpty()) return null
        val artistScores = LinkedHashMap<String, Int>()
        combined.forEachIndexed { idx, tr ->
            val weight = if (idx < liked.take(12).size) 3 else 2
            val primary = tr.artist
                .split(",", "&", "|", "feat.", "ft.")
                .firstOrNull()
                ?.trim()
                .orEmpty()
            if (primary.length >= 2 &&
                !primary.equals("Unknown Artist", true) &&
                !primary.equals("YouTube Music", true) &&
                !primary.equals("Spotify Artist", true)
            ) {
                artistScores[primary] = (artistScores[primary] ?: 0) + weight
            }
        }
        val topArtists = artistScores.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(3)

        val textBlob = combined.joinToString(" ") { "${it.title} ${it.album} ${it.artist}" }.lowercase()
        val detectedMood = when {
            listOf("lofi", "lo-fi", "slowed", "reverb", "chill", "acoustic").any { textBlob.contains(it) } -> "Lo-Fi Chill"
            listOf("punjabi", "aujla", "diljit", "sidhu", "moose", "shubh", "ap dhillon").any { textBlob.contains(it) } -> "Punjabi"
            listOf("phonk", "workout", "gym", "rap", "trap", "badshah", "honey singh").any { textBlob.contains(it) } -> "Workout"
            listOf("ishq", "pyar", "love", "romantic", "arijit", "shreya", "atul", "atif").any { textBlob.contains(it) } -> "Romantic"
            listOf("90s", "retro", "kumar sanu", "udit", "alka", "rafi").any { textBlob.contains(it) } -> "90s Retro"
            listOf("weeknd", "taylor", "sheeran", "billie", "drake", "eminem", "pop").any { textBlob.contains(it) } -> "English"
            else -> "Bollywood"
        }
        val q = topArtists.take(2).joinToString(" ").ifBlank { "$detectedMood Hits" }
        return ListeningTasteProfile(
            topArtists = topArtists,
            topMoodLabel = detectedMood,
            searchQuery = q
        )
    }

    suspend fun fetchPersonalizedMix(
        recent: List<MusicTrack>,
        liked: List<MusicTrack>,
        baseTracks: List<MusicTrack>,
        filter: MusicSourceFilter,
        limit: Int = 24
    ): List<MusicTrack> = withContext(Dispatchers.IO) {
        val taste = analyzeListeningTaste(recent, liked) ?: return@withContext baseTracks.take(limit)
        val extra = mutableListOf<MusicTrack>()
        for (artist in taste.topArtists.take(2)) {
            extra.addAll(runCatching { searchTracks(artist, limit = 8, filter = filter) }.getOrDefault(emptyList()))
        }
        if (extra.size < 8) {
            extra.addAll(runCatching { searchTracks("${taste.topMoodLabel} Hits", limit = 10, filter = filter) }.getOrDefault(emptyList()))
        }
        val merged = mutableListOf<MusicTrack>()
        val maxLen = maxOf(extra.size, baseTracks.size)
        for (i in 0 until maxLen) {
            if (i < extra.size) merged.add(extra[i])
            if (i < baseTracks.size) merged.add(baseTracks[i])
        }
        merged
            .distinctBy { "${it.title.lowercase().take(24)}|${it.artist.substringBefore(",").lowercase().take(16)}" }
            .take(limit)
    }

    private fun fetchAppleMusicChartsInternal(region: String = "in", limit: Int = 25): List<MusicTrack> {
        val url = if (region == "us") APPLE_RSS_US_SONGS else APPLE_RSS_IN_SONGS
        val raw = getJsonString(url) ?: return emptyList()
        val arr = runCatching {
            JSONObject(raw).optJSONObject("feed")?.optJSONArray("results")
        }.getOrNull() ?: return emptyList()
        val out = mutableListOf<MusicTrack>()
        val n = minOf(limit, arr.length())
        for (i in 0 until n) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim()
            val title = o.optString("name", "").trim()
            val artist = o.optString("artistName", "").trim()
            val img = o.optString("artworkUrl100", "").replace("100x100bb", "600x600bb").replace("100x100", "600x600")
            val release = o.optString("releaseDate", "").take(4)
            val perma = o.optString("url", "")
            if (id.isNotBlank() && title.isNotBlank()) {
                out.add(
                    MusicTrack(
                        id = "am_$id",
                        title = title,
                        artist = artist.ifBlank { "Apple Chart Artist" },
                        album = "Apple Top ${if (region == "us") "Global" else "India"}",
                        year = release,
                        imageUrl = img,
                        permaUrl = perma,
                        sourceTag = "Apple Charts",
                        bitrateKbps = 320
                    )
                )
            }
        }
        return out
    }

    private fun fetchAppleMusicAlbumsInternal(region: String = "in", limit: Int = 15): List<MusicCollection> {
        val url = APPLE_RSS_IN_ALBUMS
        val raw = getJsonString(url) ?: return emptyList()
        val arr = runCatching {
            JSONObject(raw).optJSONObject("feed")?.optJSONArray("results")
        }.getOrNull() ?: return emptyList()
        val out = mutableListOf<MusicCollection>()
        val n = minOf(limit, arr.length())
        for (i in 0 until n) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim()
            val title = o.optString("name", "").trim()
            val artist = o.optString("artistName", "").trim()
            val img = o.optString("artworkUrl100", "").replace("100x100bb", "600x600bb").replace("100x100", "600x600")
            if (id.isNotBlank() && title.isNotBlank()) {
                out.add(
                    MusicCollection(
                        id = "am_alb_$id",
                        title = title,
                        subtitle = "$artist • Apple Album",
                        imageUrl = img,
                        type = "apple_album"
                    )
                )
            }
        }
        return out
    }

    private fun searchAppleCatalogInternal(query: String, limit: Int = 20): List<MusicTrack> {
        val url = "$ITUNES_SEARCH_BASE?term=${enc(query)}&entity=song&country=in&limit=$limit"
        val raw = getJsonString(url) ?: return emptyList()
        val arr = runCatching { JSONObject(raw).optJSONArray("results") }.getOrNull() ?: return emptyList()
        return parseItunesSongs(arr)
    }

    private fun parseItunesSongs(arr: JSONArray): List<MusicTrack> {
        val out = mutableListOf<MusicTrack>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val kind = o.optString("kind", "")
            val wrapper = o.optString("wrapperType", "")
            if (kind.isNotBlank() && kind != "song") continue
            if (wrapper == "collection") continue
            val id = o.optString("trackId", "").trim()
            val title = o.optString("trackName", "").trim()
            val artist = o.optString("artistName", "").trim()
            val album = o.optString("collectionName", "").trim()
            val durSec = (o.optLong("trackTimeMillis", 0L) / 1000L).toInt().coerceAtLeast(0)
            val year = o.optString("releaseDate", "").take(4)
            val img = o.optString("artworkUrl100", "").replace("100x100bb", "600x600bb").replace("100x100", "600x600")
            val perma = o.optString("trackViewUrl", "")
            if (id.isNotBlank() && title.isNotBlank()) {
                out.add(
                    MusicTrack(
                        id = "am_$id",
                        title = title,
                        artist = artist.ifBlank { "Artist" },
                        album = album.ifBlank { "Apple Music" },
                        durationSec = durSec,
                        year = year,
                        imageUrl = img,
                        permaUrl = perma,
                        sourceTag = "Apple Charts",
                        bitrateKbps = 320
                    )
                )
            }
        }
        return out
    }

    private fun fetchAudiusTrendingInternal(limit: Int = 20): List<MusicTrack> {
        val url = "$AUDIUS_BASE/v1/tracks/trending?app_name=Orvi&limit=$limit"
        val raw = getJsonString(url) ?: return emptyList()
        val arr = runCatching { JSONObject(raw).optJSONArray("data") }.getOrNull() ?: return emptyList()
        return parseAudiusTracks(arr)
    }

    private fun searchAudiusTracksInternal(query: String, limit: Int = 18): List<MusicTrack> {
        val url = "$AUDIUS_BASE/v1/tracks/search?query=${enc(query)}&app_name=Orvi&limit=$limit"
        val raw = getJsonString(url) ?: return emptyList()
        val arr = runCatching { JSONObject(raw).optJSONArray("data") }.getOrNull() ?: return emptyList()
        return parseAudiusTracks(arr)
    }

    private fun parseAudiusTracks(arr: JSONArray): List<MusicTrack> {
        val out = mutableListOf<MusicTrack>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim()
            val title = o.optString("title", "").trim()
            val artist = o.optJSONObject("user")?.optString("name", "")?.trim().orEmpty()
            val dur = o.optInt("duration", 0).coerceAtLeast(0)
            val artObj = o.optJSONObject("artwork")
            val img = artObj?.optString("480x480", "")
                ?.ifBlank { artObj.optString("1000x1000", "") }
                ?.ifBlank { artObj.optString("150x150", "") }
                .orEmpty()
            if (id.isNotBlank() && title.isNotBlank()) {
                val stream = "$AUDIUS_BASE/v1/tracks/$id/stream?app_name=NexPlay"
                out.add(
                    MusicTrack(
                        id = "au_$id",
                        title = title,
                        artist = artist.ifBlank { "Audius Artist" },
                        album = "Audius Open Audio",
                        durationSec = dur,
                        imageUrl = img,
                        streamUrl320 = stream,
                        streamUrl160 = stream,
                        streamUrl96 = stream,
                        sourceTag = "Audius MP3",
                        bitrateKbps = 320
                    )
                )
            }
        }
        return out
    }

    private fun parseCollections(arr: JSONArray?, defaultType: String): List<MusicCollection> {
        if (arr == null) return emptyList()
        val out = mutableListOf<MusicCollection>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim()
            val title = decodeEntities(o.optString("title", "")).trim()
            val type = o.optString("type", defaultType).ifBlank { defaultType }
            val image = highResImage(o.optString("image", ""))
            val subtitle = decodeEntities(
                o.optString("subtitle", "")
                    .ifBlank { o.optJSONObject("more_info")?.optString("song_count", "")?.let { if (it.isNotBlank()) "$it Songs" else "" } ?: "" }
            ).trim()
            if (id.isNotBlank() && title.isNotBlank()) {
                out.add(MusicCollection(id = id, title = title, subtitle = subtitle, imageUrl = image, type = type))
            }
        }
        return out
    }

    private fun parseInlineSongs(arr: JSONArray?): List<MusicTrack> {
        if (arr == null) return emptyList()
        val out = mutableListOf<MusicTrack>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("type") == "song" || o.optJSONObject("more_info")?.has("encrypted_media_url") == true) {
                parseSongObject(o)?.let { out.add(it) }
            }
        }
        return out
    }

    private fun parseSongsArray(arr: JSONArray): List<MusicTrack> {
        val out = mutableListOf<MusicTrack>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            parseSongObject(o)?.let { out.add(it) }
        }
        return out
    }

    private fun parseSongObject(o: JSONObject): MusicTrack? {
        val id = o.optString("id", "").trim()
        val rawTitle = o.optString("title", "").ifBlank { o.optString("song", "") }
        val title = decodeEntities(rawTitle).trim()
        if (id.isBlank() || title.isBlank()) return null

        val more = o.optJSONObject("more_info")
        val encUrl = more?.optString("encrypted_media_url", "")
            ?.ifBlank { o.optString("encrypted_media_url", "") }
            .orEmpty().trim()
        val decoded96 = decodeJioSaavnMediaUrl(encUrl)
        val url320 = if (decoded96.contains("_96.")) decoded96.replace("_96.", "_320.") else decoded96
        val url160 = if (decoded96.contains("_96.")) decoded96.replace("_96.", "_160.") else decoded96

        val artistsFromMore = buildArtistString(more)
        val subtitle = decodeEntities(o.optString("subtitle", "")).trim()
        val artist = artistsFromMore
            .ifBlank { decodeEntities(o.optString("primary_artists", "")) }
            .ifBlank { subtitle.substringBefore(" - ").trim() }
            .ifBlank { "Unknown Artist" }
        val album = decodeEntities(
            more?.optString("album", "")?.ifBlank { o.optString("album", "") }.orEmpty()
        ).trim()
        val dur = more?.optString("duration", "")?.toIntOrNull()
            ?: o.optString("duration", "").toIntOrNull()
            ?: 0
        val year = o.optString("year", "").trim()
        val lang = o.optString("language", "").trim()
        val image = highResImage(o.optString("image", ""))
        val hasLyrics = (more?.optString("has_lyrics", "false") ?: o.optString("has_lyrics", "false")).equals("true", true)
        val perma = o.optString("perma_url", "").trim()

        if (decoded96.isBlank() && url320.isBlank()) return null

        return MusicTrack(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationSec = dur,
            year = year,
            language = lang,
            imageUrl = image,
            encryptedMediaUrl = encUrl,
            streamUrl320 = url320,
            streamUrl160 = url160,
            streamUrl96 = decoded96,
            hasLyrics = hasLyrics,
            permaUrl = perma
        )
    }

    private fun buildArtistString(more: JSONObject?): String {
        val artistMap = more?.optJSONObject("artistMap") ?: return ""
        val primary = artistMap.optJSONArray("primary_artists")
            ?: artistMap.optJSONArray("artists")
            ?: return ""
        val names = mutableListOf<String>()
        for (i in 0 until primary.length()) {
            val a = primary.optJSONObject(i) ?: continue
            val name = decodeEntities(a.optString("name", "")).trim()
            if (name.isNotBlank() && name !in names) names.add(name)
        }
        return names.take(3).joinToString(", ")
    }

    fun decodeJioSaavnMediaUrl(encrypted: String): String {
        if (encrypted.isBlank()) return ""
        return try {
            val rawBytes = Base64.decode(encrypted.trim(), Base64.DEFAULT)
            val keySpec = SecretKeySpec(DES_KEY.toByteArray(Charsets.US_ASCII), "DES")
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec)
            val decrypted = cipher.doFinal(rawBytes)
            val url = String(decrypted, Charsets.UTF_8).trim()
            url.replace("http://", "https://")
        } catch (_: Exception) {
            ""
        }
    }

    fun filterTracksBySelectedLanguages(ctx: android.content.Context, tracks: List<MusicTrack>): List<MusicTrack> {
        val langs = MusicThemeManager.getMusicLanguages(ctx).map { it.lowercase() }.filter { it != "all" }.toSet()
        if (langs.isEmpty() || tracks.isEmpty()) return tracks

        val excludeMarkers = mutableListOf<String>()
        if (!langs.contains("tamil")) {
            excludeMarkers.addAll(listOf("tamil", "kollywood", "anirudh", "thalapathy", "vijay", "dhanush", "yuvan", "illaiyaraaja", "ilayaraja", "a.r. rahman tamil"))
        }
        if (!langs.contains("telugu")) {
            excludeMarkers.addAll(listOf("telugu", "tollywood", "pushpa", "devara", "kalki", "ss thaman", "thaman s", "devi sri prasad", "dsp", "mahesh babu", "allu arjun", "prabhas"))
        }
        if (!langs.contains("malayalam") && !langs.contains("kannada")) {
            excludeMarkers.addAll(listOf("malayalam", "kannada", "mollywood", "sandalwood", "kgf", "kantara", "fahadh"))
        }
        if (!langs.contains("bhojpuri")) {
            excludeMarkers.addAll(listOf("bhojpuri", "pawan singh", "khesari", "nirahua"))
        }
        if (!langs.contains("punjabi") && !langs.contains("hindi")) {
            excludeMarkers.addAll(listOf("punjabi", "bhangra", "sidhu moose", "diljit", "karan aujla"))
        }
        if (excludeMarkers.isEmpty()) return tracks

        val filtered = tracks.filter { tr ->
            val hay = "${tr.title} ${tr.artist} ${tr.album}".lowercase()
            excludeMarkers.none { marker -> hay.contains(marker) }
        }
        return filtered.ifEmpty { tracks }
    }

    private fun highResImage(url: String): String {
        return url.trim()
            .replace("http://", "https://")
            .replace("50x50", "500x500")
            .replace("150x150", "500x500")
            .replace("100x100bb", "600x600bb")
            .replace("200x200bb", "600x600bb")
            .replace("hqdefault.jpg", "sddefault.jpg")
            .replace("mqdefault.jpg", "hqdefault.jpg")
    }

    private fun decodeEntities(text: String): String {
        if (!text.contains('&')) return text
        return text
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun getJsonString(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", NetClient.CHROME_UA)
                .header("Accept", "application/json, text/plain, */*")
                .build()
            NetClient.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }
}
