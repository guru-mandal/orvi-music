package com.dotwave.music.music

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.dotwave.music.R
import com.dotwave.music.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MusicPlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "nexplay_music_playback"
        const val NOTIF_ID = 4091
        const val ACTION_SYNC = "com.dotwave.music.music.SYNC"
        const val ACTION_PREV = "com.dotwave.music.music.PREV"
        const val ACTION_PLAY_PAUSE = "com.dotwave.music.music.PLAY_PAUSE"
        const val ACTION_NEXT = "com.dotwave.music.music.NEXT"
        const val ACTION_STOP = "com.dotwave.music.music.STOP"

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var mediaSession: MediaSession
    private var lastArtUrl: String = ""
    private var cachedArt: Bitmap? = null
    private var foregroundStarted: Boolean = false
    private var lastNotifSig: String = ""
    private var lastNotifAtMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createChannel()
        mediaSession = MediaSession(this, "OrviSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = MusicPlayerController.togglePlayPause()
                override fun onPause() = MusicPlayerController.togglePlayPause()
                override fun onSkipToNext() = MusicPlayerController.skipNext()
                override fun onSkipToPrevious() = MusicPlayerController.skipPrevious()
                override fun onSeekTo(pos: Long) = MusicPlayerController.seekTo(pos)
                override fun onStop() = stopEverything()
            })
            isActive = true
        }
        // Immediately satisfy Android 12-15 startForegroundService deadline even before track loads
        ensureForegroundNow(buildNotification(MusicPlayerController.state.value, cachedArt))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Guarantee startForeground() only once initially; later SYNC calls go through publishNotification() throttled
        if (!foregroundStarted) {
            ensureForegroundNow(buildNotification(MusicPlayerController.state.value, cachedArt))
        }

        when (intent?.action) {
            ACTION_PREV -> MusicPlayerController.skipPrevious()
            ACTION_PLAY_PAUSE -> MusicPlayerController.togglePlayPause()
            ACTION_NEXT -> MusicPlayerController.skipNext()
            ACTION_STOP -> {
                stopEverything()
                return START_NOT_STICKY
            }
        }
        publishNotification()
        return START_NOT_STICKY
    }

    private fun ensureForegroundNow(notif: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                foregroundStarted = true
            }.onFailure {
                runCatching {
                    startForeground(NOTIF_ID, notif)
                    foregroundStarted = true
                }
            }
        } else {
            runCatching {
                startForeground(NOTIF_ID, notif)
                foregroundStarted = true
            }
        }
    }

    private fun stopEverything() {
        runCatching {
            mediaSession.setPlaybackState(
                PlaybackState.Builder()
                    .setState(PlaybackState.STATE_STOPPED, 0L, 1f)
                    .build()
            )
            mediaSession.isActive = false
        }
        MusicPlayerController.stopAndClear()
        stopForegroundCompat(true)
        runCatching {
            getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
        }
        foregroundStarted = false
        stopSelf()
    }

    private fun publishNotification() {
        val st = MusicPlayerController.state.value
        val track = st.currentTrack
        if (track == null) {
            // Only stop after startForeground() has already satisfied OS requirement
            stopForegroundCompat(true)
            foregroundStarted = false
            stopSelf()
            return
        }

        if (track.imageUrl.isNotBlank() && track.imageUrl != lastArtUrl) {
            lastArtUrl = track.imageUrl
            serviceScope.launch {
                val bmp = loadArtworkBitmap(track.imageUrl)
                if (bmp != null && lastArtUrl == track.imageUrl) {
                    cachedArt = bmp
                    val latest = MusicPlayerController.state.value
                    if (latest.currentTrack != null) {
                        publishNotificationInternal(latest, bmp)
                    }
                }
            }
        }
        publishNotificationInternal(st, if (track.imageUrl == lastArtUrl) cachedArt else null)
    }

    private fun buildNotification(st: MusicPlaybackState, artwork: Bitmap?): Notification {
        val track = st.currentTrack
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                putExtra("open_music", true)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun actionPending(action: String, req: Int): PendingIntent {
            val i = Intent(this, MusicPlaybackService::class.java).apply { this.action = action }
            return PendingIntent.getService(
                this, req, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        fun makeAction(iconRes: Int, label: String, action: String, req: Int): Notification.Action {
            val pi = actionPending(action, req)
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Notification.Action.Builder(Icon.createWithResource(this, iconRes), label, pi).build()
            } else {
                @Suppress("DEPRECATION")
                Notification.Action.Builder(iconRes, label, pi).build()
            }
        }

        val title = track?.title ?: "Orvi"
        val artist = when {
            track == null -> "Preparing audio..."
            st.isBuffering -> "Loading • ${track.artist}"
            else -> track.artist
        }
        val album = track?.album?.ifBlank { "Orvi" } ?: "Orvi"

        builder
            .setSmallIcon(R.drawable.ic_nexplay_music)
            .setContentTitle(title)
            .setContentText(artist)
            .setSubText(album)
            .setContentIntent(openAppIntent)
            .setDeleteIntent(actionPending(ACTION_STOP, 4))
            .setOngoing(st.isPlaying || st.isBuffering)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(makeAction(R.drawable.ic_p_prev, "Previous", ACTION_PREV, 1))
            .addAction(
                makeAction(
                    if (st.isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow_solid,
                    if (st.isPlaying) "Pause" else "Play",
                    ACTION_PLAY_PAUSE,
                    2
                )
            )
            .addAction(makeAction(R.drawable.ic_p_next, "Next", ACTION_NEXT, 3))
            .addAction(makeAction(R.drawable.ic_close, "Close", ACTION_STOP, 5))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        if (artwork != null) {
            builder.setLargeIcon(artwork)
        }
        return builder.build()
    }

    private fun publishNotificationInternal(st: MusicPlaybackState, artwork: Bitmap?) {
        val track = st.currentTrack ?: return
        val pbState = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or
                    PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_SKIP_TO_NEXT or
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackState.ACTION_SEEK_TO or
                    PlaybackState.ACTION_STOP
            )
            .setState(
                when {
                    st.isBuffering -> PlaybackState.STATE_BUFFERING
                    st.isPlaying -> PlaybackState.STATE_PLAYING
                    else -> PlaybackState.STATE_PAUSED
                },
                st.positionMs,
                st.playbackSpeed
            )
            .build()
        mediaSession.setPlaybackState(pbState)

        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, track.album.ifBlank { "Orvi" })
            .putLong(MediaMetadata.METADATA_KEY_DURATION, st.durationMs.coerceAtLeast(track.durationSec * 1000L))
        if (artwork != null) {
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
        }
        mediaSession.setMetadata(metaBuilder.build())

        mediaSession.isActive = true
        val now = android.os.SystemClock.elapsedRealtime()
        val sig = "${track.id}:${st.isPlaying}:${st.isBuffering}:${artwork != null}"
        if (foregroundStarted && sig == lastNotifSig && (now - lastNotifAtMs) < 350L) {
            return
        }
        lastNotifSig = sig
        lastNotifAtMs = now

        val notif = buildNotification(st, artwork)
        if (!foregroundStarted || st.isPlaying || st.isBuffering) {
            ensureForegroundNow(notif)
        } else {
            runCatching {
                getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, notif)
            }
        }
    }

    private suspend fun loadArtworkBitmap(url: String): Bitmap? {
        return try {
            val req = ImageRequest.Builder(this)
                .data(url)
                .allowHardware(false)
                .size(512)
                .build()
            val res = imageLoader.execute(req)
            if (res is SuccessResult) (res.drawable as? BitmapDrawable)?.bitmap else null
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat(removeNotification: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                stopForeground(if (removeNotification) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
            }
        } else {
            runCatching { stopForeground(removeNotification) }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Orvi",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Music playback controls & lockscreen media"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRunning = false
        foregroundStarted = false
        serviceScope.cancel()
        runCatching {
            mediaSession.isActive = false
            mediaSession.release()
        }
        super.onDestroy()
    }
}
