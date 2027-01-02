@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.orvimusic.guru.ui.player

import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import com.orvimusic.guru.data.playlist.isLikedIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.combinedClickable
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.drawable.BitmapDrawable
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.orvimusic.guru.ui.common.PredictiveBackScreen
import com.orvimusic.guru.playback.haptics.MusicHapticsConfig
import com.orvimusic.guru.playback.haptics.MusicHapticsEngineMode
import com.orvimusic.guru.playback.haptics.MusicHapticsIntensity
import com.orvimusic.guru.playback.haptics.MusicHapticsMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.lerp
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionOnScreen
import com.orvimusic.guru.ui.player.automix.AutoMixPopupState
import com.orvimusic.guru.ui.player.automix.autoMixIdentity
import com.orvimusic.guru.playback.automix.api.DeckBlendTelemetry
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import com.orvimusic.guru.ui.common.adaptiveContentWidth
import com.orvimusic.guru.ui.common.isTabletOrWideScreen
import com.orvimusic.guru.ui.theme.LocalMd3NavBar
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VolumeMute
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import com.orvimusic.guru.ui.theme.ThemedIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.isSpecified
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import androidx.media3.common.Player
import com.orvimusic.guru.data.generate.GeneratedTrack
import com.orvimusic.guru.data.lyrics.LyricsRepository
import com.orvimusic.guru.data.lyrics.LyricsResult
import com.orvimusic.guru.data.lyrics.LyricsSyncType
import kotlinx.coroutines.flow.update
import com.orvimusic.guru.data.playlist.PlaylistRepository
import com.orvimusic.guru.data.playlist.SavedPlaylist
import com.orvimusic.guru.data.playlist.LIKED_SONGS_MODE
import com.orvimusic.guru.playback.MusicPlayer
import com.orvimusic.guru.playback.MusicPlayerState
import com.orvimusic.guru.playback.PlaybackChromeState
import com.orvimusic.guru.playback.formatSampleRateKHz
import com.orvimusic.guru.playback.withoutProgress
import com.orvimusic.guru.playback.isSpatialAudioCodec
import com.orvimusic.guru.playback.qualityBadgeLabel
import com.orvimusic.guru.playback.qualityBadgeText
import com.orvimusic.guru.playback.qualityTitle
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import com.orvimusic.guru.playback.SignalPathReport
import com.orvimusic.guru.playback.PlaybackProgressState
import com.orvimusic.guru.data.artwork.ArtworkNormalizer
import com.orvimusic.guru.playback.PlayableTrack
import com.orvimusic.guru.playback.toGeneratedTrack
import com.orvimusic.guru.playback.resolve.MetadataLog
import com.orvimusic.guru.ui.common.ArtworkImage
import com.orvimusic.guru.ui.common.ArtworkViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.orvimusic.guru.ui.common.ExpressiveInlineLoadingIndicator
import com.orvimusic.guru.ui.common.ExpressiveMotion
import com.orvimusic.guru.ui.common.PlaylistCover
import com.orvimusic.guru.ui.common.TrackContextMenuSheet
import com.orvimusic.guru.ui.common.TrackMenuCapabilities
import com.orvimusic.guru.ui.common.TrackMenuTarget
import com.orvimusic.guru.ui.common.GroupGap
import com.orvimusic.guru.ui.common.groupPositionFor
import com.orvimusic.guru.ui.common.groupShape
import com.orvimusic.guru.ui.theme.LocalIosTheme
import com.orvimusic.guru.ui.theme.LocalLiquidGlass
import com.orvimusic.guru.ui.theme.LocalIsDarkTheme
import com.orvimusic.guru.ui.theme.LiquidGlassSurface
import com.orvimusic.guru.ui.theme.liquidGlass
import com.orvimusic.guru.ui.theme.liquidGlassChrome
import com.orvimusic.guru.ui.theme.liquidGlassContainerColor
import com.orvimusic.guru.ui.theme.liquidGlassSource
import com.orvimusic.guru.ui.theme.isLiquidGlassBackdropSupported
import com.orvimusic.guru.ui.theme.LocalLiquidGlassBackdrop
import com.orvimusic.guru.ui.theme.LocalLiquidGlassOverlayBackdrop
import com.orvimusic.guru.ui.theme.LiquidGlassPreset
import com.orvimusic.guru.ui.theme.Backdrop
import com.orvimusic.guru.ui.theme.rememberLayerBackdrop
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.scale
import kotlinx.coroutines.isActive
import java.nio.IntBuffer
import kotlin.time.Duration.Companion.seconds
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.abs


internal enum class BadgeTransition { NONE, FADE, MIX }

internal const val TRANSITION_BADGE_HOLD_MS = 900L

// Shows the transition label right away and keeps it for
// TRANSITION_BADGE_HOLD_MS after it ends.
internal class BadgeTransitionHold {
    private var last = BadgeTransition.NONE
    var releaseAtMs = 0L
        private set

    fun resolve(raw: BadgeTransition, nowMs: Long): BadgeTransition {
        if (raw != BadgeTransition.NONE) {
            last = raw
            releaseAtMs = Long.MAX_VALUE
            return raw
        }
        if (last == BadgeTransition.NONE) return BadgeTransition.NONE
        if (releaseAtMs == Long.MAX_VALUE) releaseAtMs = nowMs + TRANSITION_BADGE_HOLD_MS
        if (nowMs >= releaseAtMs) {
            last = BadgeTransition.NONE
            releaseAtMs = 0L
            return BadgeTransition.NONE
        }
        return last
    }
}

/** The badge's icon for the tier playing or being switched to. */
internal fun qualityGlyph(state: MusicPlayerState): ImageVector {
    val switch = state.qualitySwitch
    return when {
        switch != null -> if (switch.upgrade) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward
        isSpatialAudioCodec(state.audioCodec) -> QualityGlyphs.Spatial
        state.isLossless && ((state.samplingRateKHz ?: 44.1) > 48.0 || (state.bitDepth ?: 16) > 16) -> QualityGlyphs.HiResLossless
        state.isLossless -> QualityGlyphs.Lossless
        else -> QualityGlyphs.Standard
    }
}

private data class BadgeOutputDevice(
    val key: String,
    val label: String,
    val kind: OutputKind,
) {
    enum class OutputKind { BLUETOOTH, USB, WIRED, SPEAKER, OTHER }
}

private fun formatPhoneDisplayName(): String {
    val model = Build.MODEL.orEmpty().trim()
    val manufacturer = Build.MANUFACTURER.orEmpty().trim()
    if (model.isBlank()) return "Phone Speaker"
    if (manufacturer.isBlank()) return model
    return if (model.startsWith(manufacturer, ignoreCase = true)) {
        model
    } else {
        val cleanMfg = manufacturer.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        "$cleanMfg $model"
    }
}

private fun resolveConnectedOutputDevice(audioManager: AudioManager?): BadgeOutputDevice {
    val phoneName = formatPhoneDisplayName()
    val devices = runCatching { audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
        ?: return BadgeOutputDevice("speaker", phoneName, BadgeOutputDevice.OutputKind.SPEAKER)

    fun rank(type: Int): Int = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        AudioDeviceInfo.TYPE_HEARING_AID,
        -> 0
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        -> 1
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        -> 2
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_HDMI_ARC,
        AudioDeviceInfo.TYPE_HDMI_EARC,
        AudioDeviceInfo.TYPE_DOCK,
        -> 3
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 4
        else -> 9
    }

    val best = devices.filter { rank(it.type) < 9 }.minByOrNull { rank(it.type) }
        ?: return BadgeOutputDevice("speaker", phoneName, BadgeOutputDevice.OutputKind.SPEAKER)
    val rawName = best.productName?.toString()?.trim().orEmpty()
    val matchesPhone = rawName.isBlank() ||
        rawName.equals(Build.MODEL, ignoreCase = true) ||
        rawName.equals(phoneName, ignoreCase = true)

    return when (rank(best.type)) {
        0 -> BadgeOutputDevice(
            key = "bt:${rawName.lowercase()}",
            label = if (matchesPhone) "Bluetooth Audio" else rawName,
            kind = BadgeOutputDevice.OutputKind.BLUETOOTH,
        )
        1 -> BadgeOutputDevice(
            key = "usb:${rawName.lowercase()}",
            label = if (matchesPhone) "USB Audio" else rawName,
            kind = BadgeOutputDevice.OutputKind.USB,
        )
        2 -> BadgeOutputDevice(
            key = "wired",
            label = if (matchesPhone) "Wired Headphones" else rawName,
            kind = BadgeOutputDevice.OutputKind.WIRED,
        )
        3 -> BadgeOutputDevice(
            key = "other:${rawName.lowercase()}",
            label = if (matchesPhone) "External Audio" else rawName,
            kind = BadgeOutputDevice.OutputKind.OTHER,
        )
        else -> BadgeOutputDevice(
            key = "speaker",
            label = phoneName,
            kind = BadgeOutputDevice.OutputKind.SPEAKER,
        )
    }
}

@Composable
private fun rememberConnectedOutputDevice(): BadgeOutputDevice {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var device by remember(audioManager) { mutableStateOf(resolveConnectedOutputDevice(audioManager)) }
    DisposableEffect(audioManager) {
        if (audioManager == null) return@DisposableEffect onDispose {}
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                device = resolveConnectedOutputDevice(audioManager)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                device = resolveConnectedOutputDevice(audioManager)
            }
        }
        runCatching {
            audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        }
        device = resolveConnectedOutputDevice(audioManager)
        onDispose {
            runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
        }
    }
    return device
}

private fun outputDeviceIcon(kind: BadgeOutputDevice.OutputKind): ImageVector = when (kind) {
    BadgeOutputDevice.OutputKind.BLUETOOTH -> Icons.Rounded.BluetoothAudio
    BadgeOutputDevice.OutputKind.USB -> Icons.Rounded.Usb
    BadgeOutputDevice.OutputKind.WIRED -> Icons.Rounded.Headphones
    BadgeOutputDevice.OutputKind.SPEAKER -> Icons.Rounded.Smartphone
    BadgeOutputDevice.OutputKind.OTHER -> Icons.Rounded.Speaker
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun AppleMusicQualityBadge(
    state: MusicPlayerState,
    // Collected here: the report changes every second while playing (drift average),
    // and collecting it in the player recomposed the whole player each second.
    signalPathFlow: StateFlow<SignalPathReport>,
    isTranslucent: Boolean = false,
    autoMixUi: AutoMixPopupState,
    progressState: StateFlow<PlaybackProgressState>?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val signalPath by signalPathFlow.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val switch = state.qualitySwitch
    val baseLabel = remember(state.audioCodec, state.bitrateKbps, state.samplingRateKHz, state.bitDepth, state.isLossless, state.isCrossfading) {
        qualityBadgeLabel(state.copy(deckBlendTelemetry = DeckBlendTelemetry.IDLE))
    }

    val progress = progressState?.collectAsStateWithLifecycle()
        ?: rememberUpdatedState(PlaybackProgressState(positionMs = state.positionMs, durationMs = state.durationMs))
    val trackKey = state.current?.autoMixIdentity().orEmpty()
    val mixAvailable by remember(state.deckBlendTelemetry, autoMixUi, progress, trackKey) {
        derivedStateOf { autoMixUi.canOpen(state.deckBlendTelemetry, progress.value, trackKey) }
    }
    val rawTransition = if (state.isCrossfading && !mixAvailable) BadgeTransition.FADE else BadgeTransition.NONE
    // Crossfade keeps its existing label hold; AutoMix availability and its tap route expire together.
    val transitionHold = remember { BadgeTransitionHold() }
    var holdReleaseTick by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val observeRelease = holdReleaseTick
    val shownTransition = transitionHold.resolve(rawTransition, android.os.SystemClock.uptimeMillis())
    val pendingReleaseAtMs = if (rawTransition == BadgeTransition.NONE && shownTransition != BadgeTransition.NONE) {
        transitionHold.releaseAtMs
    } else {
        0L
    }
    LaunchedEffect(pendingReleaseAtMs) {
        if (pendingReleaseAtMs > 0L) {
            delay((pendingReleaseAtMs - android.os.SystemClock.uptimeMillis()).coerceAtLeast(0L))
            holdReleaseTick++
        }
    }
    val isMixActive = mixAvailable
    val isFadeActive = !mixAvailable && shownTransition == BadgeTransition.FADE

    // Live connected output device (Bluetooth earphones, USB DAC, wired headset, or phone model).
    val outputDevice = rememberConnectedOutputDevice()
    val canAlternateDevice = !isMixActive && !isFadeActive && switch == null
    var showDeviceMode by remember { mutableStateOf(false) }
    var lastDeviceKey by remember { mutableStateOf(outputDevice.key) }

    // Immediately show the newly connected/disconnected device for 3.2s, then auto-alternate
    // between audio quality (4.0s) and output device (3.0s).
    LaunchedEffect(outputDevice.key, canAlternateDevice) {
        if (!canAlternateDevice) {
            showDeviceMode = false
            return@LaunchedEffect
        }
        if (outputDevice.key != lastDeviceKey) {
            lastDeviceKey = outputDevice.key
            showDeviceMode = true
            delay(3200L)
            showDeviceMode = false
        }
        while (true) {
            delay(if (showDeviceMode) 3000L else 4000L)
            showDeviceMode = !showDeviceMode
        }
    }
    val showingDevice = canAlternateDevice && showDeviceMode

    val displayTitle = when {
        isMixActive -> "AutoMix"
        isFadeActive -> "Crossfade"
        switch != null -> switch.words
        else -> qualityTitle(state.audioCodec, state.isLossless, state.samplingRateKHz, state.bitDepth)
    }

    val badgeIcon = when {
        isMixActive -> QualityGlyphs.AutoMix
        isFadeActive -> QualityGlyphs.Crossfade
        else -> qualityGlyph(state)
    }

    // Translucent capsule that always contrasts with its own text, whatever
    // the cover-tinted background is (the bare label used to vanish into art
    // of a similar colour). The tint pushes away from the text colour: dark
    // veil under light text, light veil under dark text, plus a hairline edge.
    val ios = LocalIosTheme.current && com.orvimusic.guru.ui.skin.LocalSkin.current == null
    val darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val lightCapsule = !isTranslucent && !darkTheme
    val baseCapsuleColor = when {
        ios && isTranslucent -> Color.White.copy(alpha = 0.14f)
        ios && darkTheme -> Color.White.copy(alpha = 0.12f)
        ios -> Color.Black.copy(alpha = 0.08f)
        isTranslucent -> Color.Black.copy(alpha = 0.30f)
        darkTheme -> Color.Black.copy(alpha = 0.32f)
        else -> Color.White.copy(alpha = 0.62f)
    }
    // One progress value drives the whole AutoMix look (size, colour, neon) so entering and
    // leaving it morphs from/to the quality pill instead of snapping.
    val mixState = animateFloatAsState(
        targetValue = if (isMixActive) 1f else 0f,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "AutoMixMorph",
    )
    val mix = mixState.value
    val isSignature = com.orvimusic.guru.ui.theme.LocalOrviSignatureTheme.current
    val isDotMatrix = com.orvimusic.guru.ui.theme.LocalDotMatrixTheme.current
    val isOrviTune = com.orvimusic.guru.ui.theme.LocalOrviTuneTheme.current
    val orviCyberBadge = isSignature && !ios && !isMixActive && !isFadeActive && mix < 0.05f
    val dotMatrixBadge = isDotMatrix && !ios && !isMixActive && !isFadeActive && mix < 0.05f
    val orviTuneBadge = isOrviTune && !ios && !isMixActive && !isFadeActive && mix < 0.05f
    val orviGradientBrush = remember {
        Brush.horizontalGradient(
            listOf(Color(0xFFFF2E5B), Color(0xFFA855F7), Color(0xFF22D3EE)),
        )
    }
    val orviTuneGradientBrush = remember {
        Brush.horizontalGradient(
            listOf(Color(0xFFF59E0B), Color(0xFF10B981)),
        )
    }
    val capsuleColor = lerp(
        when {
            orviTuneBadge && !lightCapsule -> Color(0xFF1A1410).copy(alpha = 0.94f)
            dotMatrixBadge && !lightCapsule -> Color(0xFF0D0D10).copy(alpha = 0.94f)
            orviCyberBadge && !lightCapsule -> Color(0xFF0F0B1E).copy(alpha = 0.90f)
            else -> baseCapsuleColor
        },
        Color.Black.copy(alpha = 0.55f),
        mix,
    )
    val targetTint = when {
        // Two decks are live during a transition, so the signal path report
        // flips between them; keep a neutral tint until it settles.
        (isMixActive || isFadeActive) && isTranslucent -> Color.White.copy(alpha = 0.95f)
        // The mix capsule is always dark, so its label is white in every theme.
        isMixActive -> Color.White.copy(alpha = 0.95f)
        isFadeActive -> MaterialTheme.colorScheme.onSurface
        signalPath.bitPerfect -> if (lightCapsule) Color(0xFF8A6A00) else Color(0xFFE6C15A)
        signalPath.directToHal -> if (lightCapsule) Color(0xFF1B6E62) else Color(0xFF7FD3C3)
        signalPath.clockFallbackResampled -> if (lightCapsule) Color(0xFFA35200) else Color(0xFFFFB74D)
        isTranslucent -> Color.White.copy(alpha = 0.95f)
        else -> MaterialTheme.colorScheme.onSurface
    }

    val tintColor by animateColorAsState(targetTint, tween(380), label = "BadgeTint")
    val neonPhase = if (mix > 0.01f) {
        rememberInfiniteTransition(label = "AutoMixNeon").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                tween(3600, easing = androidx.compose.animation.core.LinearEasing),
            ),
            label = "AutoMixNeonPhase",
        )
    } else {
        null
    }
    val badgeTextStyle = MaterialTheme.typography.labelSmall.let {
        if (it.fontSize.isSpecified) it.copy(fontSize = it.fontSize * (1f + 0.09f * mix)) else it
    }

    val badgeShape = when {
        dotMatrixBadge -> RoundedCornerShape(6.dp)
        ios && !isMixActive -> RoundedCornerShape(6.dp)
        else -> CircleShape
    }
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                // Size animates first so the capsule itself glides when the
                // label changes (Lossless -> AutoMix -> Hi-Res ...).
                .animateContentSize()
                .onGloballyPositioned {
                    autoMixUi.badgeBounds = androidx.compose.ui.geometry.Rect(
                        it.positionOnScreen(), Size(it.size.width.toFloat(), it.size.height.toFloat()),
                    )
                }
                .clip(badgeShape)
                .background(capsuleColor)
                .then(
                    when {
                        neonPhase != null -> Modifier.autoMixNeonBorder(neonPhase) { mixState.value }
                        orviTuneBadge -> Modifier.border(width = 1.4.dp, brush = orviTuneGradientBrush, shape = badgeShape)
                        dotMatrixBadge -> Modifier.border(width = 1.2.dp, color = Color(0xFF2B2B33), shape = badgeShape)
                        orviCyberBadge -> Modifier.border(width = 1.4.dp, brush = orviGradientBrush, shape = badgeShape)
                        else -> Modifier
                    },
                )
                .combinedClickable(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClick()
                    },
                )
                .padding(
                    start = androidx.compose.ui.unit.lerp(if (ios) 7.dp else 9.dp, 11.dp, mix),
                    end = androidx.compose.ui.unit.lerp(if (ios) 7.dp else 8.dp, 10.dp, mix),
                    top = androidx.compose.ui.unit.lerp(if (ios) 3.dp else 4.dp, 6.dp, mix),
                    bottom = androidx.compose.ui.unit.lerp(if (ios) 3.dp else 4.dp, 6.dp, mix),
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            val fullText = when {
                isMixActive || isFadeActive || switch != null -> displayTitle
                showingDevice -> outputDevice.label
                else -> qualityBadgeText(displayTitle, baseLabel)
            }
            val deviceAccentTint = when {
                orviTuneBadge && !lightCapsule -> Color(0xFF10B981)
                dotMatrixBadge && !lightCapsule -> Color(0xFFD71921)
                orviCyberBadge && !lightCapsule -> Color(0xFF22D3EE)
                else -> tintColor
            }
            when {
                showingDevice -> {
                    Icon(
                        imageVector = outputDeviceIcon(outputDevice.kind),
                        contentDescription = null,
                        tint = deviceAccentTint,
                        modifier = Modifier.size(if (ios) 12.dp else 13.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                orviTuneBadge -> {
                    OrviTuneVuBadgeMeter(isPlaying = state.isPlaying)
                    Spacer(Modifier.width(6.dp))
                }
                dotMatrixBadge -> {
                    DotMatrixBadgeGrid(isPlaying = state.isPlaying)
                    Spacer(Modifier.width(6.dp))
                }
                orviCyberBadge -> {
                    OrviBadgeEqualizer(isPlaying = state.isPlaying, dotMatrix = false)
                    Spacer(Modifier.width(6.dp))
                }
                else -> {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = tintColor,
                        modifier = Modifier.size(androidx.compose.ui.unit.lerp(if (ios) 12.dp else 13.dp, 15.dp, mix)),
                    )
                    Spacer(Modifier.width(androidx.compose.ui.unit.lerp(4.dp, 5.dp, mix)))
                }
            }
            AnimatedContent(
                targetState = fullText,
                transitionSpec = {
                    (slideInVertically(tween(260)) { it / 2 } + fadeIn(tween(220))) togetherWith
                        (slideOutVertically(tween(220)) { -it / 2 } + fadeOut(tween(180)))
                },
                label = "QualityBadgeText",
            ) { label ->
                Text(
                    text = label,
                    style = badgeTextStyle.copy(
                        fontSize = if (ios && !isMixActive) 10.5.sp else badgeTextStyle.fontSize,
                        fontFamily = if (dotMatrixBadge) androidx.compose.ui.text.font.FontFamily.Monospace else badgeTextStyle.fontFamily,
                        fontWeight = FontWeight(androidx.compose.ui.util.lerp(if (ios) 600 else 700, 900, mix)),
                        letterSpacing = if (dotMatrixBadge) 0.8.sp else if (ios && !isMixActive) 0.3.sp else 0.4.sp,
                    ),
                    color = when {
                        orviTuneBadge && !lightCapsule -> Color(0xFFFEF3C7)
                        dotMatrixBadge && !lightCapsule -> Color.White
                        orviCyberBadge && !lightCapsule -> if (signalPath.bitPerfect) Color(0xFFE6C15A) else Color(0xFFF5F3FF)
                        else -> tintColor
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
            }
            if (!ios || isMixActive) {
                Spacer(Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                    contentDescription = null,
                    tint = if (orviCyberBadge && !lightCapsule) Color(0xFF22D3EE).copy(alpha = 0.85f) else tintColor.copy(alpha = 0.6f),
                    modifier = Modifier.size(9.dp),
                )
            }
        }
    }
}

// Neon rim for the AutoMix pill: a hue-cycling sweep plus a soft inner glow. The phase is
// read in the draw phase so the animation never recomposes the badge.
private fun Modifier.autoMixNeonBorder(
    phase: androidx.compose.runtime.State<Float>,
    visibility: () -> Float,
): Modifier =
    drawWithContent {
        drawContent()
        val show = visibility()
        val brush = Brush.sweepGradient(
            List(7) { Color.hsv((phase.value + it * 60f) % 360f, 0.85f, 1f) },
        )
        val stroke = 2.dp.toPx()
        drawRoundRect(
            brush = brush,
            alpha = 0.30f * show,
            cornerRadius = CornerRadius(size.height / 2f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke * 4f),
        )
        drawRoundRect(
            brush = brush,
            alpha = show,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius((size.height - stroke) / 2f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
        )
    }

@Composable
private fun DotMatrixBadgeGrid(isPlaying: Boolean) {
    val transition = if (isPlaying) rememberInfiniteTransition(label = "DotMatrixLed") else null
    val p0 = transition?.animateFloat(0.2f, 1f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "d0")
    val p1 = transition?.animateFloat(1f, 0.3f, infiniteRepeatable(tween(340), RepeatMode.Reverse), label = "d1")
    val p2 = transition?.animateFloat(0.4f, 1f, infiniteRepeatable(tween(480), RepeatMode.Reverse), label = "d2")
    Canvas(modifier = Modifier.size(width = 13.dp, height = 12.dp)) {
        val levels = listOf(p0?.value ?: 0.65f, p1?.value ?: 1f, p2?.value ?: 0.5f)
        val dotRadius = 1.4.dp.toPx()
        val colStep = (size.width - dotRadius * 2f) / 2f
        val rowStep = (size.height - dotRadius * 2f) / 2f
        for (c in 0..2) {
            val activeRows = (levels[c] * 3f).toInt().coerceIn(1, 3)
            for (r in 0..2) {
                val fromBottom = 2 - r
                val lit = fromBottom < activeRows
                val isPeak = fromBottom == 2 && lit
                drawCircle(
                    color = when {
                        isPeak -> Color(0xFFD71921)
                        lit -> Color.White
                        else -> Color(0xFF2B2B33)
                    },
                    radius = dotRadius,
                    center = Offset(dotRadius + c * colStep, dotRadius + r * rowStep),
                )
            }
        }
    }
}

@Composable
private fun OrviTuneVuBadgeMeter(isPlaying: Boolean) {
    val transition = if (isPlaying) rememberInfiniteTransition(label = "OrviTuneVu") else null
    val b0 = transition?.animateFloat(0.35f, 1f, infiniteRepeatable(tween(390), RepeatMode.Reverse), label = "v0")
    val b1 = transition?.animateFloat(0.95f, 0.35f, infiniteRepeatable(tween(310), RepeatMode.Reverse), label = "v1")
    val b2 = transition?.animateFloat(0.45f, 1f, infiniteRepeatable(tween(440), RepeatMode.Reverse), label = "v2")
    val b3 = transition?.animateFloat(0.85f, 0.3f, infiniteRepeatable(tween(360), RepeatMode.Reverse), label = "v3")
    val colors = remember { listOf(Color(0xFFF59E0B), Color(0xFFFB923C), Color(0xFFFBBF24), Color(0xFF10B981)) }
    Canvas(modifier = Modifier.size(width = 14.dp, height = 13.dp)) {
        val bw = 2.1.dp.toPx()
        val gap = (size.width - bw * 4f) / 3f
        val fracs = listOf(b0?.value ?: 0.5f, b1?.value ?: 0.9f, b2?.value ?: 0.65f, b3?.value ?: 0.45f)
        fracs.forEachIndexed { i, f ->
            val bh = (size.height * f).coerceAtLeast(bw)
            drawRoundRect(
                color = colors[i],
                topLeft = Offset(i * (bw + gap), size.height - bh),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(bw / 2f),
            )
        }
    }
}

@Composable
private fun OrviBadgeEqualizer(isPlaying: Boolean, dotMatrix: Boolean = false) {
    val barColors = remember(dotMatrix) {
        if (dotMatrix) listOf(Color.White, Color(0xFFD71921), Color.White)
        else listOf(Color(0xFFFF2E5B), Color(0xFFA855F7), Color(0xFF22D3EE))
    }
    val transition = if (isPlaying) rememberInfiniteTransition(label = "OrviBadgeEq") else null
    val h0 = transition?.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq0",
    )
    val h1 = transition?.animateFloat(
        initialValue = 1f,
        targetValue = 0.32f,
        animationSpec = infiniteRepeatable(tween(360, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq1",
    )
    val h2 = transition?.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(480, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq2",
    )
    Canvas(modifier = Modifier.size(width = 12.dp, height = 13.dp)) {
        val barWidth = 2.4.dp.toPx()
        val gap = (size.width - barWidth * 3f) / 2f
        val fractions = listOf(h0?.value ?: 0.52f, h1?.value ?: 0.92f, h2?.value ?: 0.68f)
        fractions.forEachIndexed { index, fraction ->
            val barHeight = (size.height * fraction).coerceAtLeast(barWidth)
            val x = index * (barWidth + gap)
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                color = barColors[index],
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}
