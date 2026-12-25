package com.dotwave.music.music

import android.content.Context
import android.content.Intent
import androidx.lifecycle.LifecycleOwner

object NowPlayingSheet {
    fun show(context: Context, @Suppress("UNUSED_PARAMETER") owner: LifecycleOwner) {
        if (MusicPlayerController.state.value.currentTrack == null) return
        context.startActivity(Intent(context, MusicPlayerActivity::class.java))
    }
}
