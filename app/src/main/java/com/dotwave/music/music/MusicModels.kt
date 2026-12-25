package com.dotwave.music.music

import java.io.Serializable

enum class MusicRepeatMode {
    OFF, ALL, ONE
}

enum class MusicSourceFilter(val label: String) {
    ALL("All"),
    APPLE_MUSIC("Apple"),
    JIOSAAVN("JioSaavn"),
    SPOTIFY("Spotify"),
    YOUTUBE("YouTube"),
    AMAZON("Amazon"),
    AUDIUS("Audius")
}

data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val year: String = "",
    val language: String = "",
    val imageUrl: String = "",
    val encryptedMediaUrl: String = "",
    val streamUrl320: String = "",
    val streamUrl160: String = "",
    val streamUrl96: String = "",
    val hasLyrics: Boolean = false,
    val permaUrl: String = "",
    val localUri: String = "",
    val youtubeUrl: String = "",
    val sourceTag: String = "320kbps",
    val bitrateKbps: Int = 320
) : Serializable {

    fun bestPlayableUrl(preferredQuality: String = "auto"): String {
        if (localUri.isNotBlank()) return localUri
        return when (preferredQuality) {
            "96" -> streamUrl96.ifBlank { streamUrl160.ifBlank { streamUrl320 } }
            "160" -> streamUrl160.ifBlank { streamUrl320.ifBlank { streamUrl96 } }
            else -> streamUrl320.ifBlank { streamUrl160.ifBlank { streamUrl96 } }
        }
    }

    fun availableQualities(): List<Pair<String, String>> {
        if (localUri.isNotBlank()) return listOf("local" to "Original File")
        val list = mutableListOf<Pair<String, String>>()
        list.add("auto" to "Auto (Best)")
        if (streamUrl320.isNotBlank()) list.add("320" to "320 kbps HD")
        if (streamUrl160.isNotBlank()) list.add("160" to "160 kbps HQ")
        if (streamUrl96.isNotBlank()) list.add("96" to "96 kbps Saver")
        if (list.size == 1 && youtubeUrl.isNotBlank()) {
            list.add("320" to "High (YT Audio)")
            list.add("160" to "Medium (YT Audio)")
            list.add("96" to "Low (Data Saver)")
        }
        return list
    }

    fun downloadTargetUrl(): String {
        return when {
            localUri.isNotBlank() -> localUri
            youtubeUrl.isNotBlank() && streamUrl320.isBlank() -> YouTubeNewPipeSource.downloadUrlToken(youtubeUrl)
            else -> bestPlayableUrl()
        }
    }

    fun displayQualityBadge(): String {
        return when {
            localUri.startsWith("content://", true) -> "LOCAL MP3"
            localUri.startsWith("file://", true) -> "OFFLINE"
            youtubeUrl.isNotBlank() -> if (bitrateKbps > 0 && streamUrl320.isNotBlank()) "YT ${bitrateKbps}k" else "YT MUSIC"
            sourceTag.contains("Audius", true) -> "AUDIUS HD"
            sourceTag.contains("Apple", true) && streamUrl320.isBlank() -> "APPLE CHART"
            streamUrl320.isNotBlank() -> "320kbps"
            else -> sourceTag.ifBlank { "HD AUDIO" }
        }
    }

    fun formattedDuration(): String {
        val total = durationSec.coerceAtLeast(0)
        val m = total / 60
        val s = total % 60
        return String.format("%d:%02d", m, s)
    }
}

data class MusicCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val type: String
) : Serializable

data class MusicArtist(
    val id: String,
    val name: String,
    val imageUrl: String
) : Serializable

data class MusicHomeFeed(
    val charts: List<MusicCollection>,
    val playlists: List<MusicCollection>,
    val newAlbums: List<MusicCollection>,
    val trendingTracks: List<MusicTrack>,
    val appleChartsTracks: List<MusicTrack> = emptyList(),
    val appleAlbums: List<MusicCollection> = emptyList(),
    val curatedPlaylists: List<MusicCollection> = emptyList(),
    val audiusTrending: List<MusicTrack> = emptyList(),
    val spotifyPlaylists: List<MusicCollection> = emptyList(),
    val spotifyTracks: List<MusicTrack> = emptyList(),
    val youtubePlaylists: List<MusicCollection> = emptyList()
)

data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricsData(
    val plainLyrics: String = "",
    val syncedLines: List<SyncedLyricLine> = emptyList()
)

data class MusicUserPlaylist(
    val id: String,
    val name: String,
    val tracks: List<MusicTrack> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
) : Serializable

data class MusicPlaybackState(
    val currentTrack: MusicTrack? = null,
    val queue: List<MusicTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: MusicRepeatMode = MusicRepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerEndMs: Long = 0L,
    val likedIds: Set<String> = emptySet(),
    val selectedQuality: String = "auto",
    val videoOptions: List<YouTubeNewPipeSource.VideoQualityOption> = emptyList(),
    val isVideoSearching: Boolean = false,
    val errorMessage: String? = null
)

data class MusicArtistProfile(
    val artist: MusicArtist,
    val followersLabel: String = "Verified Artist",
    val bio: String = "",
    val topSongs: List<MusicTrack> = emptyList(),
    val albums: List<MusicCollection> = emptyList(),
    val playlists: List<MusicCollection> = emptyList(),
    val similarArtists: List<MusicArtist> = emptyList()
)

data class SongDnaInfo(
    val trackTitle: String,
    val artistName: String,
    val albumTitle: String = "",
    val releaseYear: String = "",
    val artistBio: String = "",
    val artistAvatarUrl: String = "",
    val songStoryTitle: String = "Behind the Song",
    val songStory: String = "",
    val sourceTag: String = ""
)
