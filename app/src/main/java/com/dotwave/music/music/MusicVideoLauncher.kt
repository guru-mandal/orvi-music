package com.dotwave.music.music

import android.content.Context
import android.content.Intent

/**
 * Builds the Intent for launching the dedicated MusicVideoActivity player
 * with isolated YouTubeChunkedDataSource streaming, quality selection, PiP,
 * and exact timestamp handoff back to audio playback.
 */
object MusicVideoLauncher {

    fun buildIntent(
        context: Context,
        track: MusicTrack,
        options: List<YouTubeNewPipeSource.VideoQualityOption>,
        resumePositionMs: Long,
        allowOnDemandResolve: Boolean = false
    ): Intent? {
        if (options.isEmpty() && !allowOnDemandResolve) return null
        val payload = ArrayList(
            options.map { opt ->
                MusicVideoActivity.VideoOptionPayload(
                    height = opt.height,
                    label = opt.label,
                    videoUrl = opt.videoUrl,
                    audioUrl = opt.audioUrl,
                    isMuxed = opt.isMuxed
                )
            }
        )
        return Intent(context, MusicVideoActivity::class.java).apply {
            putExtra(MusicVideoActivity.EXTRA_TITLE, track.title)
            putExtra(MusicVideoActivity.EXTRA_ARTIST, track.artist)
            putExtra(MusicVideoActivity.EXTRA_YOUTUBE_URL, track.youtubeUrl)
            putExtra(MusicVideoActivity.EXTRA_RESUME_POS_MS, resumePositionMs.coerceAtLeast(0L))
            putExtra(MusicVideoActivity.EXTRA_OPTIONS, payload)
        }
    }
}
