package com.orvimusic.guru.ui.player

import androidx.compose.animation.core.tween
import com.orvimusic.guru.ui.theme.LocalRenderingPolicy
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.sharp.MusicNote as SharpMusicNote
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.orvimusic.guru.ui.theme.ThemedIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orvimusic.guru.R
import com.orvimusic.guru.data.wrapped.bestPartJumpMs
import com.orvimusic.guru.playback.MediaType
import com.orvimusic.guru.playback.PlayableTrack
import com.orvimusic.guru.playback.PlaybackProgressState
import com.orvimusic.guru.ui.common.ExpressiveMotion
import com.orvimusic.guru.ui.theme.LiquidGlassPreset
import com.orvimusic.guru.ui.theme.LocalDotMatrixTheme
import com.orvimusic.guru.ui.theme.LocalLiquidGlass
import com.orvimusic.guru.ui.theme.LocalOrviSignatureTheme
import com.orvimusic.guru.ui.theme.LocalOrviTuneTheme
import com.orvimusic.guru.ui.theme.liquidGlassChrome
import com.orvimusic.guru.ui.theme.liquidGlassContainerColor
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The button leaves this long before the best part plays by itself. */
private const val LEAVES_BEFORE_MS = 3_000L

/** Where the best part of [track] starts while playback is still ahead of it, else null. */
@Composable
internal fun rememberBestPartAhead(
    track: PlayableTrack,
    lyricsState: LyricsUiState,
    progressState: StateFlow<PlaybackProgressState>,
    lyricsOffsetMs: Long,
): Long? {
    // Only the values that matter: the position itself changes 16 times a second.
    val durationMs by remember(progressState) {
        progressState.map { it.durationMs }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(0L)
    val trackKey = lyricsTrackKey(track)
    val lines = eligibleSyncedLines(lyricsState, trackKey)
    // Lyrics can arrive over 10 s into a song: wait for them, so the target does not change under a tap.
    val lyricsPending = lyricsState is LyricsUiState.Loading ||
        (lyricsState as? LyricsUiState.Success)?.trackKey.let { it != null && it != trackKey }
    val bestPart = remember(lines, lyricsPending, durationMs, lyricsOffsetMs, track.mediaType) {
        if (lyricsPending || track.mediaType == MediaType.PODCAST_EPISODE) null
        else bestPartJumpMs(durationMs, lines.orEmpty(), lyricsOffsetMs)
    }
    val ahead by remember(progressState, bestPart) {
        progressState.map { bestPart != null && it.positionMs < bestPart - LEAVES_BEFORE_MS }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(false)
    return bestPart.takeIf { ahead }
}

/** Offers a jump to the best part of a song until playback gets there. */
@Composable
internal fun BestPartButton(
    track: PlayableTrack,
    lyricsState: LyricsUiState,
    progressState: StateFlow<PlaybackProgressState>,
    lyricsOffsetMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    bestPart: Long? = rememberBestPartAhead(track, lyricsState, progressState, lyricsOffsetMs),
) {
    val animate = compact && LocalRenderingPolicy.current.decorativeMotion && !rememberPlayerReduceMotion()
    AnimatedVisibility(
        visible = bestPart != null,
        modifier = modifier,
        enter = if (!compact) fadeIn(ExpressiveMotion.effectsDefault())
            else fadeIn(tween(if (animate) 120 else 0, delayMillis = if (animate) 120 else 0)),
        exit = if (!compact) fadeOut(ExpressiveMotion.effectsDefault())
            else fadeOut(tween(if (animate) 90 else 0)),
    ) {
        val foreground = LocalPlayerForeground.current
        val isSignature = LocalOrviSignatureTheme.current && !com.orvimusic.guru.ui.theme.LocalIosTheme.current
        val isDotMatrix = LocalDotMatrixTheme.current && !com.orvimusic.guru.ui.theme.LocalIosTheme.current
        val isOrviTune = LocalOrviTuneTheme.current && !com.orvimusic.guru.ui.theme.LocalIosTheme.current
        val chipShape = when {
            isDotMatrix -> RoundedCornerShape(8.dp)
            isOrviTune -> RoundedCornerShape(10.dp)
            else -> CircleShape
        }
        val bestIcon = when {
            isOrviTune -> Icons.Rounded.AutoAwesome
            isDotMatrix -> SharpMusicNote
            else -> Icons.Rounded.MusicNote
        }
        Row(
            modifier = Modifier
                .heightIn(min = if (compact) 44.dp else 48.dp)
                .clip(chipShape)
                .clickable(role = Role.Button) { bestPart?.let(onSeek) }
                .padding(vertical = if (compact) 4.dp else 6.dp)
                .clip(chipShape)
                .then(
                    when {
                        isOrviTune -> Modifier
                            .background(Color(0xFF1A1410).copy(alpha = 0.94f))
                            .border(
                                width = 1.2.dp,
                                brush = Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFF10B981))),
                                shape = chipShape,
                            )
                        isDotMatrix -> Modifier
                            .background(Color(0xFF0D0D10).copy(alpha = 0.94f))
                            .border(1.2.dp, Color(0xFF2B2B33), chipShape)
                        isSignature -> Modifier
                            .background(Color(0xFF0F0B1E).copy(alpha = 0.88f))
                            .border(
                                width = 1.2.dp,
                                brush = Brush.horizontalGradient(listOf(Color(0xFFFF2E5B), Color(0xFFA855F7), Color(0xFF22D3EE))),
                                shape = chipShape,
                            )
                        else -> Modifier
                            .liquidGlassChrome(chipShape, LocalLiquidGlass.current, LiquidGlassPreset.FloatingControls)
                            .background(liquidGlassContainerColor(foreground.copy(alpha = 0.14f)))
                    },
                )
                .padding(horizontal = 16.dp, vertical = if (compact) 4.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                bestIcon,
                contentDescription = null,
                tint = when {
                    isOrviTune -> Color(0xFFF59E0B)
                    isDotMatrix -> Color(0xFFD71921)
                    isSignature -> Color(0xFFFF2E5B)
                    else -> foreground
                },
                modifier = Modifier.size(16.dp),
            )
            Text(
                stringResource(R.string.player_best_part),
                style = when {
                    isDotMatrix -> MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.5.sp,
                    )
                    isOrviTune -> MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.3.sp)
                    else -> MaterialTheme.typography.labelLarge
                },
                color = when {
                    isOrviTune -> Color(0xFFFEF3C7)
                    isDotMatrix || isSignature -> Color.White
                    else -> foreground
                },
                maxLines = 1,
            )
        }
    }
}
