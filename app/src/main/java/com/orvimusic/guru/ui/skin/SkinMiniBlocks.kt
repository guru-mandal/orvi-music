package com.orvimusic.guru.ui.skin

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orvimusic.guru.data.skin.Skin
import com.orvimusic.guru.data.skin.SkinMini
import com.orvimusic.guru.data.skin.SkinPlayer
import com.orvimusic.guru.ui.player.LocalMusicPlayer
import com.orvimusic.guru.ui.player.LocalPlayerViewModel
import com.orvimusic.guru.ui.player.LyricsUiState
import com.orvimusic.guru.ui.player.rememberPlayerWindowActive
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The mini bar's face built from the skin's blocks, placed over the bar like a free-form page.
 * The host keeps the bar's taps, swipes and insets; a block that takes a tap takes it first.
 */
@Composable
internal fun SkinMiniBlocks(skin: Skin, spec: SkinMini, ink: Color, onExpand: () -> Unit) {
    val player = LocalMusicPlayer.current
    // The full state, not the bar's slim one: blocks can show and react to any of it. Only skins with blocks pay for it.
    val state by player.state.collectAsStateWithLifecycle()
    val track = state.current ?: return
    val viewModel = LocalPlayerViewModel.current
    val likedKeys by (viewModel?.likedTrackKeys ?: remember { MutableStateFlow(emptySet<String>()) }).collectAsStateWithLifecycle()
    val page = SkinPage(
        skin = skin,
        spec = skin.player ?: NoPlayer,
        state = state,
        track = track,
        progressState = player.progressState,
        player = player,
        foreground = ink,
        accent = skin.player?.accent?.toColor() ?: MaterialTheme.colorScheme.primary,
        isLiked = viewModel?.isLiked(track, likedKeys) == true,
        active = state.isPlaying && rememberPlayerWindowActive(),
        onToggleLiked = { viewModel?.toggleLiked(track) },
        onOpenLyrics = onExpand,
        onOpenQueue = onExpand,
        onCollapse = {},
        toggled = remember(skin.id) { mutableStateMapOf() },
        actions = remember(skin.id) { SkinActions() },
    )
    val motion = rememberSkinMotionHost(page, open = true, LyricsUiState.Idle, 0L)
    val touch = remember { SkinTouch() }
    CompositionLocalProvider(LocalSkinMotionHost provides motion, LocalContentColor provides ink, *rememberSkinPageLocals(page, null, touch)) {
        SkinFreePage(page, spec.blocks, Modifier.fillMaxSize())
        SkinGoHost(page)
    }
    SkinActionHost(page)
}

private val NoPlayer = SkinPlayer(layout = emptyList())
