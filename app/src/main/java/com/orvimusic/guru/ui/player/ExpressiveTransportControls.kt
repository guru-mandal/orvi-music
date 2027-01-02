package com.orvimusic.guru.ui.player

import com.orvimusic.guru.ui.theme.LocalIosTheme
import com.orvimusic.guru.ui.skin.SkinCornerShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import com.orvimusic.guru.ui.theme.ThemedIcon as Icon
import androidx.compose.material3.MaterialTheme
import com.orvimusic.guru.ui.theme.LiquidGlassSurface
import com.orvimusic.guru.ui.theme.LocalLiquidGlass
import com.orvimusic.guru.ui.theme.LiquidGlassPreset
import com.orvimusic.guru.ui.theme.liquidGlassChrome
import com.orvimusic.guru.ui.theme.liquidGlassContainerColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.orvimusic.guru.data.local.NowPlayingDesign
import com.orvimusic.guru.playback.MusicPlayerState
import com.orvimusic.guru.ui.common.ExpressiveMotion
import kotlinx.coroutines.launch

@Composable
internal fun ExpressiveTransportControls(
    design: NowPlayingDesign,
    state: MusicPlayerState,
    onPrevious: () -> Unit,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    isTranslucent: Boolean = false,
) {
    val shape: Shape = when (design) {
        NowPlayingDesign.ORBIT, NowPlayingDesign.APPLE_MUSIC -> CircleShape
        NowPlayingDesign.MOSAIC -> SkinCornerShape(topStart = 32.dp, topEnd = 8.dp, bottomEnd = 32.dp, bottomStart = 8.dp)
        NowPlayingDesign.FOCUS -> SkinCornerShape(50)
        NowPlayingDesign.SOUNDCLOUD -> SkinCornerShape(8.dp)
        NowPlayingDesign.MINIMAL -> SkinCornerShape(14.dp)
        else -> SkinCornerShape(24.dp)
    }
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, ExpressiveMotion.spatialSpring(), label = "transportPress")
    val playPulse = remember { Animatable(1f) }
    val expressiveCorner by animateDpAsState(
        targetValue = when {
            design == NowPlayingDesign.ORBIT || design == NowPlayingDesign.APPLE_MUSIC -> 50.dp
            design == NowPlayingDesign.SOUNDCLOUD -> 6.dp
            design == NowPlayingDesign.MINIMAL -> 16.dp
            state.isPlaying -> 18.dp
            else -> 32.dp
        },
        animationSpec = ExpressiveMotion.spatialSpring(),
        label = "expressivePlayCorner",
    )
    val playShape: Shape = when (design) {
        NowPlayingDesign.ORBIT, NowPlayingDesign.APPLE_MUSIC -> CircleShape
        NowPlayingDesign.SOUNDCLOUD -> SkinCornerShape(6.dp)
        NowPlayingDesign.MINIMAL -> SkinCornerShape(16.dp)
        NowPlayingDesign.MOSAIC -> SkinCornerShape(
            topStart = expressiveCorner,
            topEnd = 10.dp,
            bottomEnd = expressiveCorner,
            bottomStart = 10.dp,
        )
        else -> SkinCornerShape(expressiveCorner)
    }
    val previousInteraction = remember { MutableInteractionSource() }
    val previousPressed by previousInteraction.collectIsPressedAsState()
    val previousScale by animateFloatAsState(if (previousPressed) 0.88f else 1f, ExpressiveMotion.spatialSpring(), label = "previousPress")
    val prevNudge = remember { Animatable(0f) }
    val nextInteraction = remember { MutableInteractionSource() }
    val nextPressed by nextInteraction.collectIsPressedAsState()
    val nextScale by animateFloatAsState(if (nextPressed) 0.88f else 1f, ExpressiveMotion.spatialSpring(), label = "nextPress")
    val nextNudge = remember { Animatable(0f) }
    val scheme = MaterialTheme.colorScheme
    val isSignature = com.orvimusic.guru.ui.theme.LocalOrviSignatureTheme.current && !LocalIosTheme.current
    val glass = if (isSignature) false else LocalLiquidGlass.current
    val foreground = LocalPlayerForeground.current
    val solidContainer = LocalPlayerButtonContainer.current
    val solidContent = LocalPlayerButtonContent.current
    val useTranslucent = glass || isTranslucent
    val sideColor = if (isSignature) {
        Color(0xFF0F0B1E).copy(alpha = 0.92f)
    } else {
        liquidGlassContainerColor(
            if (!useTranslucent && solidContainer != null) solidContainer else foreground.copy(alpha = 0.14f),
        )
    }
    val sideContent = if (!useTranslucent && solidContent != null) solidContent else foreground
    val primaryColor = if (isSignature) Color(0xFF110B22).copy(alpha = 0.95f) else if (useTranslucent) foreground.copy(alpha = 0.14f) else scheme.primary
    val primaryContent = if (isSignature) Color.White else if (useTranslucent) foreground else scheme.onPrimary
    val orviCyberRing = remember {
        Brush.horizontalGradient(listOf(Color(0xFFFF2E5B), Color(0xFFA855F7), Color(0xFF22D3EE)))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        LiquidGlassSurface(
            onClick = hapticClick {
                scope.launch {
                    prevNudge.snapTo(-10f)
                    prevNudge.animateTo(0f, ExpressiveMotion.spatialFast())
                }
                onPrevious()
            },
            shape = shape,
            color = sideColor,
            contentColor = if (isSignature) Color(0xFFFF2E5B) else sideContent,
            glassModifier = Modifier.liquidGlassChrome(shape, glass, LiquidGlassPreset.PlayerControls, interactionSource = previousInteraction),
            interactionSource = previousInteraction,
            modifier = Modifier
                .size(52.dp)
                .then(if (isSignature) Modifier.border(1.6.dp, Color(0xFFFF2E5B), shape) else Modifier)
                .graphicsLayer { scaleX = previousScale; scaleY = previousScale },
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(if (LocalIosTheme.current) 36.dp else 28.dp).graphicsLayer { translationX = prevNudge.value })
            }
        }
        LiquidGlassSurface(
            onClick = hapticClick {
                scope.launch {
                    playPulse.snapTo(1.07f)
                    playPulse.animateTo(1f, spring(dampingRatio = 0.50f, stiffness = 420f))
                }
                onPlay()
            },
            glassModifier = Modifier.liquidGlassChrome(playShape, glass, LiquidGlassPreset.PlayerControls, interactionSource = interaction),
            interactionSource = interaction,
            shape = playShape,
            color = if (isSignature) primaryColor else liquidGlassContainerColor(primaryColor),
            contentColor = primaryContent,
            modifier = Modifier.weight(1f, fill = false)
                .widthIn(min = 64.dp, max = if (design == NowPlayingDesign.ORBIT) 80.dp else if (design == NowPlayingDesign.FOCUS) 112.dp else 160.dp)
                .height(if (design == NowPlayingDesign.FOCUS) 64.dp else 72.dp)
                .then(if (isSignature) Modifier.border(2.0.dp, orviCyberRing, playShape) else Modifier)
                .playerLikePauseTarget()
                .graphicsLayer {
                    val s = scale * playPulse.value
                    scaleX = s
                    scaleY = s
                },
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.isBuffering) CircularProgressIndicator(Modifier.size(28.dp), color = primaryContent)
                else AnimatedContent(
                    targetState = state.isPlaying,
                    transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.82f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.82f)) },
                    label = "playPauseIcon",
                ) { isPlaying ->
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (isPlaying) "Pause" else "Play",
                        Modifier.size(36.dp),
                    )
                }
            }
        }
        LiquidGlassSurface(
            onClick = hapticClick {
                scope.launch {
                    nextNudge.snapTo(10f)
                    nextNudge.animateTo(0f, ExpressiveMotion.spatialFast())
                }
                onNext()
            },
            shape = shape,
            color = sideColor,
            contentColor = if (isSignature) Color(0xFF22D3EE) else sideContent,
            glassModifier = Modifier.liquidGlassChrome(shape, glass, LiquidGlassPreset.PlayerControls, interactionSource = nextInteraction),
            interactionSource = nextInteraction,
            modifier = Modifier
                .size(52.dp)
                .then(if (isSignature) Modifier.border(1.6.dp, Color(0xFF22D3EE), shape) else Modifier)
                .playerLikeNextTarget()
                .graphicsLayer { scaleX = nextScale; scaleY = nextScale },
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(if (LocalIosTheme.current) 36.dp else 28.dp).graphicsLayer { translationX = nextNudge.value })
            }
        }
    }
}
