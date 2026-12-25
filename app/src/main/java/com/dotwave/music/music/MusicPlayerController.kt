package com.dotwave.music.music

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.animation.DecelerateInterpolator
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.dotwave.music.player.PlayerMediaCache
import com.dotwave.music.utils.NetClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import org.json.JSONArray
import org.json.JSONObject

object MusicPlayerController {

    private const val PREFS_MUSIC = "nexplay_music_prefs"
    private const val KEY_LIKED = "liked_songs_json"
    private const val KEY_RECENT = "recent_songs_json"
    private const val KEY_LAST_QUEUE = "last_session_queue_json"
    private const val KEY_LAST_INDEX = "last_session_index"
    private const val KEY_LAST_POS_MS = "last_session_pos_ms"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var appContext: Context? = null
    private var player: ExoPlayer? = null
    private var initializedPrefs = false
    private val likedTracks = mutableListOf<MusicTrack>()
    private val recentTracks = mutableListOf<MusicTrack>()
    private val ytReResolveTriedIds = mutableSetOf<String>()
    private val fallbackTriedIds = mutableSetOf<String>()
    private val playbackGeneration = AtomicLong(0L)
    private var videoProbeJob: kotlinx.coroutines.Job? = null
    private var prewarmJob: kotlinx.coroutines.Job? = null
    private var sponsorJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var stereoWidener: StereoWidenerAudioProcessor? = null
    @Volatile
    private var activeSkipSegments: List<SponsorBlockHelper.SkipSegment> = emptyList()
    private val skippedSegmentStarts = mutableSetOf<Long>()
    @Volatile
    private var isVideoHandoffPaused: Boolean = false
    private var lastSavedPosAtMs: Long = 0L
    private var volumeAnimator: ValueAnimator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wasPlayingBeforeTransientFocusLoss: Boolean = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val ctx = appContext ?: return@OnAudioFocusChangeListener
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                wasPlayingBeforeTransientFocusLoss = false
                fadeOutAndPause(ctx, durationMs = 520L, abandonFocus = true)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                wasPlayingBeforeTransientFocusLoss = player?.isPlaying == true || _state.value.isPlaying
                fadeOutAndPause(ctx, durationMs = 420L, abandonFocus = false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                animateVolumeTo(0.22f, 200L)
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                val p = player
                if (wasPlayingBeforeTransientFocusLoss && !isVideoHandoffPaused && p != null && _state.value.currentTrack != null) {
                    wasPlayingBeforeTransientFocusLoss = false
                    p.volume = 0f
                    p.play()
                    animateVolumeTo(1f, 380L)
                    startService(ctx)
                } else {
                    animateVolumeTo(1f, 320L)
                }
            }
        }
    }

    private val _state = MutableStateFlow(MusicPlaybackState())
    val state: StateFlow<MusicPlaybackState> = _state.asStateFlow()

    private val tickRunnable = object : Runnable {
        override fun run() {
            val p = player
            if (p != null && _state.value.currentTrack != null) {
                val sleepEnd = _state.value.sleepTimerEndMs
                if (sleepEnd > 0L && System.currentTimeMillis() >= sleepEnd) {
                    p.pause()
                    _state.value = _state.value.copy(sleepTimerEndMs = 0L, isPlaying = false)
                    appContext?.let { notifyServiceUpdate(it) }
                    return
                }
                val dur = p.duration.takeIf { it > 0 }
                    ?: ((_state.value.currentTrack?.durationSec ?: 0) * 1000L)
                val pos = p.currentPosition.coerceAtLeast(0L)
                _state.value = _state.value.copy(
                    positionMs = pos,
                    bufferedPositionMs = p.bufferedPosition.coerceAtLeast(0L),
                    durationMs = dur.coerceAtLeast(0L),
                    isPlaying = p.isPlaying
                )
                appContext?.let { ctx ->
                    if (p.isPlaying && MusicThemeManager.isSponsorBlockEnabled(ctx)) {
                        val seg = activeSkipSegments.firstOrNull { s ->
                            pos in s.startMs until (s.endMs - 400L) && skippedSegmentStarts.add(s.startMs)
                        }
                        if (seg != null) {
                            p.seekTo(seg.endMs)
                        }
                    }
                    val crossfadeMs = MusicThemeManager.getCrossfadeSec(ctx) * 1000L
                    if (crossfadeMs > 0L && p.isPlaying && dur > crossfadeMs + 6000L && volumeAnimator?.isRunning != true) {
                        val remaining = dur - pos
                        if (remaining in 50L..crossfadeMs) {
                            p.volume = (remaining.toFloat() / crossfadeMs.toFloat()).coerceIn(0.12f, 1f)
                        } else if (p.volume < 0.99f) {
                            p.volume = 1f
                        }
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastSavedPosAtMs >= 5_000L || !p.isPlaying) {
                        lastSavedPosAtMs = now
                        saveLastPosition(ctx, pos)
                    }
                }
                if (p.isPlaying) {
                    mainHandler.postDelayed(this, 450L)
                }
            }
        }
    }

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        YouTubeNewPipeSource.initContext(app)
        if (!initializedPrefs) {
            initializedPrefs = true
            val p = app.getSharedPreferences(PREFS_MUSIC, Context.MODE_PRIVATE)
            likedTracks.clear()
            likedTracks.addAll(deserializeTracks(p.getString(KEY_LIKED, null)))
            recentTracks.clear()
            recentTracks.addAll(deserializeTracks(p.getString(KEY_RECENT, null)))
            _state.value = _state.value.copy(
                likedIds = likedTracks.map { it.id }.toSet(),
                selectedQuality = MusicThemeManager.getAudioQuality(app)
            )
        }
    }

    @OptIn(UnstableApi::class)
    private fun ensurePlayer(context: Context): ExoPlayer {
        init(context)
        player?.let { return it }
        val app = context.applicationContext
        val okFactory = OkHttpDataSource.Factory(NetClient.audioStreamClient)
        val resolvingHttp = ResolvingDataSource.Factory(okFactory) { dataSpec ->
            val headers = YouTubeNewPipeSource.mediaHeadersForUrl(dataSpec.uri.toString())
            dataSpec.buildUpon()
                .setHttpRequestHeaders(dataSpec.httpRequestHeaders + headers)
                .build()
        }
        val chunkedHttp = YouTubeChunkedDataSource.Factory(resolvingHttp, 393_216L)
        val cachedFactory = PlayerMediaCache.wrapDataSourceFactory(app, DefaultDataSource.Factory(app, chunkedHttp))
        val mediaSourceFactory = DefaultMediaSourceFactory(cachedFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                60_000,   // min buffer 60s so mobile speed drops never stall playback
                180_000,  // max buffer 3m for uninterrupted YouTube & JioSaavn playback
                1_200,    // smooth start threshold
                2_500     // stable rebuffer threshold (no rapid stutter loop)
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val widener = stereoWidener ?: StereoWidenerAudioProcessor().also {
            it.width = MusicThemeManager.getStereoWidth(app)
            stereoWidener = it
        }
        val renderersFactory = object : DefaultRenderersFactory(app) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf(widener))
                    .build()
            }
        }
        val p = ExoPlayer.Builder(app, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        p.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                MusicAudioFx.attach(app, audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                mainHandler.removeCallbacks(tickRunnable)
                if (isPlaying) mainHandler.post(tickRunnable)
                notifyServiceUpdate(app)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val buffering = playbackState == Player.STATE_BUFFERING
                val dur = p.duration.takeIf { it > 0 }
                    ?: ((_state.value.currentTrack?.durationSec ?: 0) * 1000L)
                _state.value = _state.value.copy(
                    isBuffering = buffering,
                    durationMs = dur.coerceAtLeast(0L)
                )
                if (playbackState == Player.STATE_ENDED) {
                    handleTrackEnded(app)
                } else {
                    notifyServiceUpdate(app)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val track = _state.value.currentTrack
                val currentUri = p.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
                val resumeMs = maxOf(p.currentPosition, _state.value.positionMs).coerceAtLeast(0L)
                val currentGen = playbackGeneration.get()
                if (track != null) {
                    // 1) Step down bitrate while preserving exact playback position
                    if (track.streamUrl160.isNotBlank() && currentUri == track.streamUrl320 && currentUri != track.streamUrl160) {
                        playResolvedUri(app, track, track.streamUrl160, resumePositionMs = resumeMs, gen = currentGen)
                        return
                    }
                    if (track.streamUrl96.isNotBlank() && currentUri == track.streamUrl160 && currentUri != track.streamUrl96) {
                        playResolvedUri(app, track, track.streamUrl96, resumePositionMs = resumeMs, gen = currentGen)
                        return
                    }

                    // 2) For YouTube tracks, first refresh fresh InnerTube / NewPipe stream URL and resume at same position
                    if (track.youtubeUrl.isNotBlank() && ytReResolveTriedIds.add(track.id)) {
                        YouTubeNewPipeSource.invalidateCache(track.youtubeUrl)
                        _state.value = _state.value.copy(isBuffering = true, errorMessage = null)
                        scope.launch {
                            val fresh = kotlinx.coroutines.withContext(Dispatchers.IO) {
                                YouTubeNewPipeSource.resolveAudioStreams(track.youtubeUrl)
                            }
                            if (playbackGeneration.get() != currentGen || _state.value.currentTrack?.id != track.id) {
                                return@launch
                            }
                            if (fresh != null && fresh.highUrl.isNotBlank() && fresh.highUrl != currentUri) {
                                val updated = track.copy(
                                    streamUrl320 = fresh.highUrl,
                                    streamUrl160 = fresh.medUrl,
                                    streamUrl96 = fresh.lowUrl,
                                    bitrateKbps = fresh.highBitrate,
                                    sourceTag = "YT ${fresh.highBitrate}k"
                                )
                                val q = _state.value.queue.map { if (it.id == updated.id) updated else it }
                                _state.value = _state.value.copy(currentTrack = updated, queue = q, errorMessage = null)
                                val url = updated.bestPlayableUrl(MusicThemeManager.getAudioQuality(app))
                                playResolvedUri(app, updated, url, resumePositionMs = resumeMs, gen = currentGen)
                                return@launch
                            }
                            attemptCrossSourceFallback(app, track, resumeMs, currentGen)
                        }
                        return
                    }

                    // 3) Cross-source failover (YT <-> JioSaavn HD) preserving resume position
                    if (fallbackTriedIds.add(track.id)) {
                        attemptCrossSourceFallback(app, track, resumeMs, currentGen)
                        return
                    }
                }
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Audio stream interrupted. Tap play to retry."
                )
                notifyServiceUpdate(app)
            }
        })
        player = p
        MusicAudioFx.attach(app, p.audioSessionId)
        return p
    }

    private fun attemptCrossSourceFallback(
        app: Context,
        track: MusicTrack,
        resumeMs: Long,
        gen: Long
    ) {
        scope.launch {
            val fallback = if (track.youtubeUrl.isNotBlank()) {
                MusicRepository.searchJioSaavnMatch(track.title, track.artist)
            } else {
                val yt = runCatching { YouTubeNewPipeSource.searchSongs("${track.title} ${track.artist}", 3) }
                    .getOrDefault(emptyList())
                    .firstOrNull()
                if (yt != null) MusicRepository.resolveStreamUrlsIfNeeded(yt) else null
            }
            if (playbackGeneration.get() != gen || _state.value.currentTrack?.id != track.id) return@launch
            val fallbackUrl = fallback?.bestPlayableUrl(MusicThemeManager.getAudioQuality(app)).orEmpty()
            if (fallback != null && fallbackUrl.isNotBlank()) {
                val merged = track.copy(
                    streamUrl320 = fallback.streamUrl320,
                    streamUrl160 = fallback.streamUrl160,
                    streamUrl96 = fallback.streamUrl96,
                    sourceTag = fallback.sourceTag,
                    bitrateKbps = fallback.bitrateKbps
                )
                val q = _state.value.queue.map { if (it.id == merged.id) merged else it }
                _state.value = _state.value.copy(currentTrack = merged, queue = q, errorMessage = null)
                playResolvedUri(app, merged, fallbackUrl, resumePositionMs = resumeMs, gen = gen)
                return@launch
            }
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Audio stream unavailable"
            )
            notifyServiceUpdate(app)
        }
    }

    fun audioSessionId(): Int = player?.audioSessionId ?: 0

    fun playQueue(context: Context, tracks: List<MusicTrack>, startIndex: Int = 0, resumePositionMs: Long = 0L) {
        if (tracks.isEmpty()) return
        val gen = playbackGeneration.incrementAndGet()
        val idx = startIndex.coerceIn(0, tracks.lastIndex)
        val app = context.applicationContext
        val langFiltered = MusicRepository.filterTracksBySelectedLanguages(app, tracks)
        val finalTracks = if (langFiltered.any { it.id == tracks[idx].id }) langFiltered else listOf(tracks[idx]) + langFiltered.filterNot { it.id == tracks[idx].id }
        val finalIdx = finalTracks.indexOfFirst { it.id == tracks[idx].id }.coerceAtLeast(0)
        val rawTrack = finalTracks[finalIdx]
        val track = MusicRepository.getCachedResolvedTrack(rawTrack.id)?.takeIf {
            it.bestPlayableUrl().isNotBlank()
        } ?: rawTrack
        val effectiveQueue = if (track !== rawTrack) {
            finalTracks.mapIndexed { i, t -> if (i == finalIdx) track else t }
        } else {
            finalTracks
        }
        init(context)
        isVideoHandoffPaused = false
        ytReResolveTriedIds.remove(track.id)
        fallbackTriedIds.remove(track.id)
        recordRecent(app, track)
        saveLastSession(app, effectiveQueue, finalIdx, resumePositionMs)
        _state.value = _state.value.copy(
            currentTrack = track,
            queue = effectiveQueue,
            currentIndex = finalIdx,
            isBuffering = true,
            positionMs = resumePositionMs,
            bufferedPositionMs = 0L,
            durationMs = track.durationSec * 1000L,
            videoOptions = emptyList(),
            isVideoSearching = MusicThemeManager.isVideoBgEnabled(app) && !track.localUri.startsWith("content://", true),
            errorMessage = null
        )
        startAndPlayTrack(app, track, gen, resumePositionMs = resumePositionMs)
        probePlayableVideoAsync(app, track, gen)
        if ((effectiveQueue.size - finalIdx <= 2) && MusicThemeManager.isAutoplaySimilar(app)) {
            autoPopulateSimilarQueue(app, track, gen)
        } else {
            prewarmNextInQueue(app, effectiveQueue, finalIdx, gen)
        }
    }

    private fun autoPopulateSimilarQueue(app: Context, seed: MusicTrack, gen: Long) {
        if (seed.localUri.startsWith("content://", true)) return
        scope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(if (_state.value.queue.size <= 1) 80L else 450L)
            if (playbackGeneration.get() != gen) return@launch
            val cleanTitle = seed.title.replace(Regex("""\([^)]*\)|\[[^\]]*]"""), "").trim()
            val cleanArtist = seed.artist.substringBefore(",").trim()
                .takeIf { !it.equals("Unknown", true) && !it.equals("Spotify Artist", true) && !it.equals("YouTube", true) }
                .orEmpty()
            val langs = MusicThemeManager.getMusicLanguages(app).filter { it != "all" }
            val langTag = langs.firstOrNull().orEmpty()
            val baseSeedQuery = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
            val artistQuery = listOf(cleanArtist.ifBlank { cleanTitle }, langTag, "hits")
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (baseSeedQuery.isBlank() && artistQuery.isBlank()) return@launch
            val ytRadio = runCatching {
                YouTubeNewPipeSource.searchSongs("${baseSeedQuery.ifBlank { artistQuery }} $langTag", 12)
            }.getOrDefault(emptyList())
            val catalogRadio = runCatching {
                val similarByArtist = if (cleanArtist.isNotBlank()) {
                    MusicRepository.searchTracks("$cleanArtist $langTag", limit = 12)
                } else emptyList()
                val similarByTitle = MusicRepository.searchTracks(artistQuery, limit = 12)
                (similarByArtist + similarByTitle).distinctBy { it.id }
            }.getOrDefault(emptyList())
            val combined = MusicRepository.filterTracksBySelectedLanguages(
                app,
                (catalogRadio + ytRadio).distinctBy { it.id }
            ).filter { tr -> tr.id != seed.id && _state.value.queue.none { it.id == tr.id } }
                .take(16)
            if (combined.isEmpty() || playbackGeneration.get() != gen) return@launch
            val cur = _state.value
            if (cur.currentTrack?.id == seed.id) {
                val merged = (cur.queue + combined).distinctBy { it.id }
                _state.value = cur.copy(queue = merged)
                prewarmNextInQueue(app, merged, cur.currentIndex.coerceAtLeast(0), gen)
            }
        }
    }

    private fun prewarmNextInQueue(app: Context, tracks: List<MusicTrack>, curIdx: Int, gen: Long) {
        prewarmJob?.cancel()
        if (tracks.size <= 1) return
        val upcomingIndices = listOf(
            (curIdx + 1) % tracks.size,
            (curIdx + 2) % tracks.size,
            (curIdx + 3) % tracks.size
        ).distinct()
        prewarmJob = scope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(700L)
            for ((offsetIdx, nextIdx) in upcomingIndices.withIndex()) {
                if (playbackGeneration.get() != gen) return@launch
                val nextTrack = tracks.getOrNull(nextIdx) ?: continue
                val resolved = runCatching { MusicRepository.resolveStreamUrlsIfNeeded(nextTrack) }.getOrNull() ?: continue
                if (offsetIdx == 0) {
                    val url = resolved.bestPlayableUrl(MusicThemeManager.getAudioQuality(app))
                    if (url.startsWith("http", true)) {
                        runCatching {
                            val rb = okhttp3.Request.Builder()
                                .url(url)
                                .header("Range", "bytes=0-65535")
                            YouTubeNewPipeSource.mediaHeadersForUrl(url).forEach { (k, v) -> rb.header(k, v) }
                            NetClient.audioStreamClient.newCall(rb.build()).execute().use { resp ->
                                resp.body?.byteStream()?.use { stream ->
                                    val buf = ByteArray(8192)
                                    while (stream.read(buf) > 0) { /* warm DNS + TLS + moov header */ }
                                }
                            }
                        }
                    }
                }
                if (playbackGeneration.get() == gen && resolved != nextTrack) {
                    val curState = _state.value
                    val q = curState.queue.map { if (it.id == resolved.id) resolved else it }
                    _state.value = curState.copy(queue = q)
                }
            }
        }
    }

    fun ensureVideoOptions(context: Context) {
        val cur = _state.value
        val tr = cur.currentTrack ?: return
        if (tr.localUri.startsWith("content://", true) || cur.videoOptions.isNotEmpty() || cur.isVideoSearching) return
        val app = context.applicationContext
        val gen = playbackGeneration.get()
        probePlayableVideoAsync(app, tr, gen, forceProbe = true)
    }

    private fun probePlayableVideoAsync(app: Context, track: MusicTrack, gen: Long, forceProbe: Boolean = false) {
        videoProbeJob?.cancel()
        if ((!forceProbe && !MusicThemeManager.isVideoBgEnabled(app)) || track.localUri.startsWith("content://", true)) {
            _state.value = _state.value.copy(isVideoSearching = false)
            return
        }
        _state.value = _state.value.copy(isVideoSearching = true)
        videoProbeJob = scope.launch(Dispatchers.IO) {
            if (playbackGeneration.get() != gen || _state.value.currentTrack?.id != track.id) return@launch
            val streams = runCatching {
                YouTubeNewPipeSource.resolvePlayableVideoForTrack(track.title, track.artist, track.youtubeUrl)
            }.getOrDefault(emptyList())
            if (playbackGeneration.get() == gen && _state.value.currentTrack?.id == track.id) {
                _state.value = _state.value.copy(
                    videoOptions = streams,
                    isVideoSearching = false
                )
            }
        }
    }

    fun playSingleTrack(context: Context, track: MusicTrack) {
        val currentQueue = _state.value.queue
        val existingIdx = currentQueue.indexOfFirst { it.id == track.id }
        if (existingIdx >= 0) {
            playQueue(context, currentQueue, existingIdx)
        } else {
            val newQueue = listOf(track) + currentQueue.filterNot { it.id == track.id }.take(39)
            playQueue(context, newQueue, 0)
        }
    }

    fun playLocalAudioUri(context: Context, uri: Uri) {
        val app = context.applicationContext
        init(app)
        var title = "Local Audio"
        var artist = "Device Storage"
        var album = "Local MP3"
        var durSec = 0

        runCatching {
            app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameCol >= 0) {
                    val fileName = cursor.getString(nameCol).orEmpty()
                    if (fileName.isNotBlank()) {
                        title = fileName.substringBeforeLast(".")
                    }
                }
            }
        }
        var mmr: MediaMetadataRetriever? = null
        runCatching {
            mmr = MediaMetadataRetriever()
            mmr?.setDataSource(app, uri)
            mmr?.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let { title = it }
            mmr?.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let { artist = it }
            mmr?.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }?.let { album = it }
            durSec = ((mmr?.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L).toInt()
        }
        runCatching { mmr?.release() }

        val track = MusicTrack(
            id = "local_${uri.toString().hashCode()}",
            title = title,
            artist = artist,
            album = album,
            durationSec = durSec,
            localUri = uri.toString()
        )
        playSingleTrack(app, track)
    }

    fun setAudioQuality(context: Context, quality: String) {
        val app = context.applicationContext
        MusicThemeManager.setAudioQuality(app, quality)
        val cur = _state.value
        _state.value = cur.copy(selectedQuality = quality)
        val tr = cur.currentTrack ?: return
        if (tr.localUri.isNotBlank()) return
        val gen = playbackGeneration.incrementAndGet()
        val resumeMs = player?.currentPosition ?: cur.positionMs
        val targetUrl = tr.bestPlayableUrl(quality)
        if (targetUrl.isNotBlank()) {
            playResolvedUri(app, tr, targetUrl, resumePositionMs = resumeMs, gen = gen)
        } else {
            startAndPlayTrack(app, tr, gen)
        }
    }

    private fun startAndPlayTrack(
        context: Context,
        track: MusicTrack,
        gen: Long = playbackGeneration.get(),
        resumePositionMs: Long = 0L
    ) {
        val qual = MusicThemeManager.getAudioQuality(context)
        val readyUrl = track.bestPlayableUrl(qual)
        if (readyUrl.isNotBlank()) {
            playResolvedUri(context, track, readyUrl, resumePositionMs = resumePositionMs, gen = gen)
        } else {
            // Immediately stop old track so skipping YouTube songs never stutters or replays old audio while resolving
            mainHandler.post {
                if (playbackGeneration.get() == gen) {
                    cancelVolumeAnimator()
                    player?.let { p ->
                        p.playWhenReady = false
                        p.pause()
                        p.clearMediaItems()
                    }
                }
            }
            scope.launch {
                val resolved = MusicRepository.resolveStreamUrlsIfNeeded(track)
                if (playbackGeneration.get() != gen || _state.value.currentTrack == null) return@launch
                val url = resolved.bestPlayableUrl(MusicThemeManager.getAudioQuality(context))
                if (url.isBlank()) {
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        isPlaying = false,
                        errorMessage = "Song stream unavailable"
                    )
                } else {
                    val q = _state.value.queue.map { if (it.id == resolved.id) resolved else it }
                    _state.value = _state.value.copy(currentTrack = resolved, queue = q)
                    playResolvedUri(context, resolved, url, resumePositionMs = resumePositionMs, gen = gen)
                }
            }
        }
    }

    private fun playResolvedUri(
        context: Context,
        track: MusicTrack,
        uriStr: String,
        resumePositionMs: Long = 0L,
        gen: Long = playbackGeneration.get()
    ) {
        mainHandler.post {
            if (playbackGeneration.get() != gen || _state.value.currentTrack == null) return@post
            activeSkipSegments = emptyList()
            skippedSegmentStarts.clear()
            sponsorJob?.cancel()
            val ytVid = SponsorBlockHelper.extractVideoId(track)
            if (ytVid != null && MusicThemeManager.isSponsorBlockEnabled(context)) {
                sponsorJob = scope.launch {
                    val segs = SponsorBlockHelper.getSkipSegments(ytVid)
                    if (playbackGeneration.get() == gen && _state.value.currentTrack?.id == track.id) {
                        activeSkipSegments = segs
                    }
                }
            }
            val p = ensurePlayer(context)
            p.setMediaItem(MediaItem.fromUri(uriStr))
            val pitch = MusicThemeManager.getPlaybackPitch(context)
            p.setPlaybackParameters(PlaybackParameters(_state.value.playbackSpeed, pitch))
            p.prepare()
            if (resumePositionMs > 0L) {
                p.seekTo(resumePositionMs)
            }
            if (isVideoHandoffPaused) {
                p.playWhenReady = false
            } else {
                cancelVolumeAnimator()
                val fadeSec = MusicThemeManager.getCrossfadeSec(context)
                requestMusicAudioFocus(context)
                if (fadeSec > 0 && resumePositionMs == 0L) {
                    p.volume = 0.14f
                    p.playWhenReady = true
                    animateVolumeTo(1f, minOf(fadeSec * 420L, 1400L))
                } else {
                    p.volume = 1f
                    p.playWhenReady = true
                }
                startService(context)
            }
            notifyServiceUpdate(context)
        }
    }

    fun setSleepTimer(minutes: Int) = setSleepTimerMinutes(minutes)

    fun sleepTimerRemainingMs(): Long {
        val endMs = _state.value.sleepTimerEndMs
        return if (endMs > 0L) (endMs - System.currentTimeMillis()).coerceAtLeast(0L) else 0L
    }

    fun setSleepTimerMinutes(minutes: Int) {
        val endMs = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L
        _state.value = _state.value.copy(sleepTimerEndMs = endMs)
    }

    fun enqueueNext(context: Context, track: MusicTrack) {
        val cur = _state.value
        val q = cur.queue.toMutableList()
        if (q.isEmpty()) {
            playQueue(context, listOf(track), 0)
            return
        }
        val currentId = cur.currentTrack?.id
        if (track.id == currentId) return
        val existingIdx = q.indexOfFirst { it.id == track.id }
        var curIdx = cur.currentIndex
        if (existingIdx >= 0) {
            q.removeAt(existingIdx)
            if (existingIdx < curIdx) curIdx = (curIdx - 1).coerceAtLeast(0)
        }
        val insertAt = (curIdx + 1).coerceIn(0, q.size)
        q.add(insertAt, track)
        _state.value = cur.copy(queue = q, currentIndex = curIdx)
    }

    fun addToQueue(context: Context, track: MusicTrack) {
        val cur = _state.value
        val q = cur.queue.toMutableList()
        if (q.isEmpty()) {
            playQueue(context, listOf(track), 0)
            return
        }
        if (q.none { it.id == track.id }) {
            q.add(track)
            _state.value = cur.copy(queue = q)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val cur = _state.value
        val q = cur.queue.toMutableList()
        if (fromIndex !in q.indices || toIndex !in q.indices || fromIndex == toIndex) return
        val item = q.removeAt(fromIndex)
        q.add(toIndex, item)
        val newCurIdx = cur.currentTrack?.let { ct -> q.indexOfFirst { it.id == ct.id } } ?: cur.currentIndex
        _state.value = cur.copy(queue = q, currentIndex = newCurIdx.coerceAtLeast(0))
    }

    fun removeFromQueue(index: Int) {
        val cur = _state.value
        val q = cur.queue.toMutableList()
        if (index !in q.indices) return
        if (index == cur.currentIndex) return // keep currently playing item intact
        q.removeAt(index)
        val newCurIdx = if (index < cur.currentIndex) cur.currentIndex - 1 else cur.currentIndex
        _state.value = cur.copy(queue = q, currentIndex = newCurIdx.coerceIn(0, q.lastIndex.coerceAtLeast(0)))
    }

    fun clearUpcomingQueue() {
        val cur = _state.value
        val track = cur.currentTrack ?: return
        _state.value = cur.copy(queue = listOf(track), currentIndex = 0)
    }

    fun pauseForVideoHandoff() {
        isVideoHandoffPaused = true
        mainHandler.post {
            player?.pause()
        }
    }

    fun returnFromVideoHandoff(positionMs: Long, resumeAudio: Boolean) {
        isVideoHandoffPaused = false
        mainHandler.post {
            val p = player ?: return@post
            val safe = positionMs.coerceAtLeast(0L)
            p.seekTo(safe)
            _state.value = _state.value.copy(positionMs = safe)
            if (resumeAudio) {
                cancelVolumeAnimator()
                p.volume = 1f
                appContext?.let { requestMusicAudioFocus(it) }
                p.play()
                appContext?.let { startService(it) }
            }
            appContext?.let { notifyServiceUpdate(it) }
        }
    }

    fun restoreLastSessionIfEmpty(context: Context) {
        val app = context.applicationContext
        init(app)
        if (_state.value.currentTrack != null) return
        if (!MusicThemeManager.isResumeLastSession(app)) return
        val prefs = app.getSharedPreferences(PREFS_MUSIC, Context.MODE_PRIVATE)
        val q = deserializeTracks(prefs.getString(KEY_LAST_QUEUE, null))
        if (q.isEmpty()) return
        val idx = prefs.getInt(KEY_LAST_INDEX, 0).coerceIn(0, q.lastIndex)
        val pos = prefs.getLong(KEY_LAST_POS_MS, 0L).coerceAtLeast(0L)
        val track = q[idx]
        _state.value = _state.value.copy(
            currentTrack = track,
            queue = q,
            currentIndex = idx,
            positionMs = pos,
            durationMs = track.durationSec * 1000L,
            isPlaying = false,
            isBuffering = false
        )
    }

    private fun saveLastSession(context: Context, queue: List<MusicTrack>, index: Int, posMs: Long) {
        persistTracks(context, KEY_LAST_QUEUE, queue.take(40))
        context.getSharedPreferences(PREFS_MUSIC, Context.MODE_PRIVATE).edit()
            .putInt(KEY_LAST_INDEX, index)
            .putLong(KEY_LAST_POS_MS, posMs)
            .apply()
    }

    private fun saveLastPosition(context: Context, posMs: Long) {
        context.getSharedPreferences(PREFS_MUSIC, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_POS_MS, posMs)
            .apply()
    }

    fun togglePlayPause() {
        val ctx = appContext ?: return
        val cur = _state.value
        val curTrack = cur.currentTrack ?: return
        val p = player
        if (p == null || p.currentMediaItem == null) {
            playQueue(ctx, cur.queue.ifEmpty { listOf(curTrack) }, cur.currentIndex.coerceAtLeast(0), cur.positionMs)
            return
        }
        mainHandler.post {
            if (p.isPlaying) {
                p.pause()
            } else {
                if (p.playbackState == Player.STATE_ENDED) {
                    p.seekTo(0L)
                }
                cancelVolumeAnimator()
                p.volume = 1f
                wasPlayingBeforeTransientFocusLoss = false
                requestMusicAudioFocus(ctx)
                p.play()
                startService(ctx)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        mainHandler.post {
            val p = player ?: return@post
            val safe = positionMs.coerceAtLeast(0L)
            p.seekTo(safe)
            _state.value = _state.value.copy(positionMs = safe)
            appContext?.let { notifyServiceUpdate(it) }
        }
    }

    fun skipNext() {
        val ctx = appContext ?: return
        val st = _state.value
        val q = st.queue
        if (q.isEmpty()) return
        val nextIdx = if (st.shuffleEnabled && q.size > 1) {
            var r = (q.indices).random()
            if (r == st.currentIndex) r = (st.currentIndex + 1) % q.size
            r
        } else {
            (st.currentIndex + 1) % q.size
        }
        playQueue(ctx, q, nextIdx)
    }

    fun skipPrevious() {
        val ctx = appContext ?: return
        val p = player
        if (p != null && p.currentPosition > 3500L) {
            seekTo(0L)
            return
        }
        val st = _state.value
        val q = st.queue
        if (q.isEmpty()) return
        val prevIdx = if (st.currentIndex - 1 >= 0) st.currentIndex - 1 else q.lastIndex
        playQueue(ctx, q, prevIdx)
    }

    fun toggleShuffle() {
        _state.value = _state.value.copy(shuffleEnabled = !_state.value.shuffleEnabled)
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            MusicRepeatMode.OFF -> MusicRepeatMode.ALL
            MusicRepeatMode.ALL -> MusicRepeatMode.ONE
            MusicRepeatMode.ONE -> MusicRepeatMode.OFF
        }
        _state.value = _state.value.copy(repeatMode = next)
    }

    fun setPlaybackSpeed(speed: Float, pitch: Float? = null) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        val ctx = appContext
        val effectivePitch = (pitch ?: ctx?.let { MusicThemeManager.getPlaybackPitch(it) } ?: 1.0f).coerceIn(0.6f, 1.5f)
        if (pitch != null && ctx != null) {
            MusicThemeManager.setPlaybackPitch(ctx, effectivePitch)
        }
        _state.value = _state.value.copy(playbackSpeed = clamped)
        mainHandler.post {
            player?.setPlaybackParameters(PlaybackParameters(clamped, effectivePitch))
        }
    }

    fun setStereoWidth(context: Context, width: Float) {
        val clamped = width.coerceIn(1.0f, 2.0f)
        MusicThemeManager.setStereoWidth(context, clamped)
        stereoWidener?.width = clamped
    }

    fun toggleLike(context: Context, track: MusicTrack) {
        init(context)
        val idx = likedTracks.indexOfFirst { it.id == track.id }
        if (idx >= 0) {
            likedTracks.removeAt(idx)
        } else {
            likedTracks.add(0, track)
        }
        persistTracks(context.applicationContext, KEY_LIKED, likedTracks)
        _state.value = _state.value.copy(likedIds = likedTracks.map { it.id }.toSet())
    }

    fun isLiked(trackId: String): Boolean = _state.value.likedIds.contains(trackId)

    fun getLikedTracks(context: Context): List<MusicTrack> {
        init(context)
        return likedTracks.toList()
    }

    fun getRecentTracks(context: Context): List<MusicTrack> {
        init(context)
        return recentTracks.toList()
    }

    fun removeRecentTrack(context: Context, trackId: String) {
        init(context)
        if (recentTracks.removeAll { it.id == trackId }) {
            persistTracks(context.applicationContext, KEY_RECENT, recentTracks)
        }
    }

    fun stopAndClear() {
        val ctx = appContext
        playbackGeneration.incrementAndGet()
        mainHandler.removeCallbacks(tickRunnable)
        _state.value = MusicPlaybackState(
            likedIds = likedTracks.map { it.id }.toSet(),
            selectedQuality = ctx?.let { MusicThemeManager.getAudioQuality(it) } ?: "auto"
        )
        mainHandler.post {
            mainHandler.removeCallbacks(tickRunnable)
            cancelVolumeAnimator()
            player?.let { p ->
                p.playWhenReady = false
                p.pause()
                p.volume = 1f
                p.stop()
                p.clearMediaItems()
            }
            if (ctx != null) {
                abandonMusicAudioFocus(ctx)
                runCatching {
                    ctx.getSystemService(android.app.NotificationManager::class.java)
                        ?.cancel(MusicPlaybackService.NOTIF_ID)
                }
                runCatching {
                    ctx.stopService(Intent(ctx, MusicPlaybackService::class.java))
                }
            }
        }
    }

    private fun handleTrackEnded(context: Context) {
        val st = _state.value
        val q = st.queue
        if (q.isEmpty()) return
        when (st.repeatMode) {
            MusicRepeatMode.ONE -> {
                player?.seekTo(0L)
                player?.play()
            }
            MusicRepeatMode.ALL -> skipNext()
            MusicRepeatMode.OFF -> {
                if (st.currentIndex + 1 < q.size) {
                    playQueue(context, q, st.currentIndex + 1)
                } else {
                    _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                    notifyServiceUpdate(context)
                }
            }
        }
    }

    private fun recordRecent(context: Context, track: MusicTrack) {
        recentTracks.removeAll { it.id == track.id }
        recentTracks.add(0, track)
        if (recentTracks.size > 40) {
            recentTracks.subList(40, recentTracks.size).clear()
        }
        persistTracks(context, KEY_RECENT, recentTracks)
        MusicLibraryStore.recordPlay(context, track)
    }

    private fun persistTracks(context: Context, key: String, list: List<MusicTrack>) {
        val arr = JSONArray()
        for (t in list) {
            arr.put(
                JSONObject().apply {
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
            )
        }
        context.getSharedPreferences(PREFS_MUSIC, Context.MODE_PRIVATE)
            .edit()
            .putString(key, arr.toString())
            .apply()
    }

    private fun deserializeTracks(raw: String?): List<MusicTrack> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<MusicTrack>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    MusicTrack(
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
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    fun fadeOutAndPause(context: Context, durationMs: Long = 480L, abandonFocus: Boolean = true) {
        val app = context.applicationContext
        mainHandler.post {
            val p = player ?: return@post
            if (!p.isPlaying && !p.playWhenReady) {
                if (abandonFocus) abandonMusicAudioFocus(app)
                return@post
            }
            cancelVolumeAnimator()
            val startVol = p.volume.coerceIn(0f, 1f)
            if (startVol <= 0.02f || durationMs <= 0L) {
                p.playWhenReady = false
                p.pause()
                p.volume = 1f
                _state.value = _state.value.copy(isPlaying = false)
                notifyServiceUpdate(app)
                if (abandonFocus) abandonMusicAudioFocus(app)
                return@post
            }
            volumeAnimator = ValueAnimator.ofFloat(startVol, 0f).apply {
                duration = durationMs
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    player?.volume = (anim.animatedValue as? Float) ?: 0f
                }
                addListener(object : AnimatorListenerAdapter() {
                    private var canceled = false
                    override fun onAnimationCancel(animation: Animator) {
                        canceled = true
                    }
                    override fun onAnimationEnd(animation: Animator) {
                        if (canceled) return
                        player?.let { ep ->
                            ep.playWhenReady = false
                            ep.pause()
                            ep.volume = 1f
                        }
                        _state.value = _state.value.copy(isPlaying = false)
                        notifyServiceUpdate(app)
                        if (abandonFocus) abandonMusicAudioFocus(app)
                    }
                })
                start()
            }
        }
    }

    private fun animateVolumeTo(target: Float, durationMs: Long) {
        mainHandler.post {
            val p = player ?: return@post
            cancelVolumeAnimator()
            val startVol = p.volume.coerceIn(0f, 1f)
            volumeAnimator = ValueAnimator.ofFloat(startVol, target.coerceIn(0f, 1f)).apply {
                duration = durationMs
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    player?.volume = (anim.animatedValue as? Float) ?: target
                }
                start()
            }
        }
    }

    private fun cancelVolumeAnimator() {
        volumeAnimator?.cancel()
        volumeAnimator = null
    }

    private fun requestMusicAudioFocus(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setWillPauseWhenDucked(false)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(audioFocusListener, mainHandler)
                .build()
                .also { audioFocusRequest = it }
            runCatching { am.requestAudioFocus(req) }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                am.requestAudioFocus(audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
        }
    }

    private fun abandonMusicAudioFocus(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { req -> runCatching { am.abandonAudioFocusRequest(req) } }
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(audioFocusListener) }
        }
    }

    private fun startService(context: Context) {
        if (_state.value.currentTrack == null) return
        val intent = Intent(context, MusicPlaybackService::class.java)
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }

    private fun notifyServiceUpdate(context: Context) {
        if (_state.value.currentTrack == null) return
        if (!MusicPlaybackService.isRunning) return
        val intent = Intent(context, MusicPlaybackService::class.java).apply {
            action = MusicPlaybackService.ACTION_SYNC
        }
        runCatching { context.startService(intent) }
    }
}
