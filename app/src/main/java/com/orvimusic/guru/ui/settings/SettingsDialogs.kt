package com.orvimusic.guru.ui.settings

import com.orvimusic.guru.ui.player.PlainSeekTrack
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import com.orvimusic.guru.ui.theme.LiquidSlider
import com.orvimusic.guru.ui.theme.floatingSegment
import androidx.compose.material.icons.rounded.PlayArrow
import com.orvimusic.guru.ui.skin.SkinCornerShape
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.input.pointer.pointerInput
import com.orvimusic.guru.data.local.SeekbarStyle
import com.orvimusic.guru.ui.player.WaveformSlider
import com.orvimusic.guru.ui.player.WavyProgressTrack
import kotlin.math.PI
import kotlin.math.sin

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Vibration
import com.orvimusic.guru.data.local.musicHapticsConfig
import com.orvimusic.guru.playback.haptics.MusicHapticsConfig
import com.orvimusic.guru.playback.haptics.MusicHapticsEngineMode
import com.orvimusic.guru.playback.haptics.MusicHapticsIntensity
import com.orvimusic.guru.playback.haptics.MusicHapticsMode
import com.orvimusic.guru.ui.player.QualityGlyphs
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.FolderOpen
import com.orvimusic.guru.ui.jam.OrviMusicJamSheet
import com.orvimusic.guru.ui.jam.OrviMusicJamViewModel
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import com.orvimusic.guru.ui.common.HeaderActionIcon
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import com.orvimusic.guru.util.BatteryOptimizationHelper
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterTiltShift
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Waves
import com.orvimusic.guru.data.local.LyricsProvider
import com.orvimusic.guru.data.local.RecommendationSource
import com.orvimusic.guru.ui.player.LyricsOffsetDialog
import com.orvimusic.guru.ui.player.LyricsSizeDialog
import androidx.compose.material.icons.rounded.FormatSize
import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.SpeakerPhone
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.AlertDialog
import com.orvimusic.guru.ui.theme.ThemedButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.blur
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orvimusic.guru.ui.theme.ThemedFilledTonalButton as FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.orvimusic.guru.data.local.AppLanguage
import com.orvimusic.guru.data.local.nativeDisplayName
import com.orvimusic.guru.data.lyrics.TRANSLATION_LANGUAGES
import com.orvimusic.guru.data.lyrics.translationLanguageName
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import java.util.Locale

import com.orvimusic.guru.ui.player.LocalMiniPlayerScrollClearance
import com.orvimusic.guru.R
import com.orvimusic.guru.data.local.AccentMode
import com.orvimusic.guru.data.local.ThemeMode
import com.orvimusic.guru.data.local.AppIcon
import com.orvimusic.guru.data.local.EQ_BAND_FREQS_HZ
import com.orvimusic.guru.data.local.EQ_MAX_GAIN_DB
import com.orvimusic.guru.data.local.EqualizerPresets
import com.orvimusic.guru.data.local.EqualizerSettings
import com.orvimusic.guru.playback.ClarityPresets
import com.orvimusic.guru.playback.LoudnessMode
import com.orvimusic.guru.data.local.eqBandLabel
import com.orvimusic.guru.ui.common.ConnectedButtonGroup
import com.orvimusic.guru.ui.common.ConnectedButtonItem
import com.orvimusic.guru.ui.common.ExpressiveHeader
import com.orvimusic.guru.ui.common.ExpressiveModalSheet
import com.orvimusic.guru.ui.common.ExpressiveSegmentedGroup
import com.orvimusic.guru.ui.common.ExpressiveSegmentedOptionRow
import com.orvimusic.guru.ui.common.groupPositionFor
import com.orvimusic.guru.ui.common.safeDrawingBottomPadding
import com.orvimusic.guru.ui.common.safeHorizontalContentPadding
import com.orvimusic.guru.ui.common.adaptiveContentWidth
import com.orvimusic.guru.ui.theme.ExpressivePillShape
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.DarkMode
import kotlin.math.roundToInt
import kotlin.math.roundToLong


/**
 * Bottom sheet to pick from 8 experimental lyrics animation physics profiles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsProviderDialog(
    current: LyricsProvider,
    onSelect: (LyricsProvider) -> Unit,
    onDismiss: () -> Unit,
) {
    val providers = LyricsProvider.entries
    ExpressiveModalSheet(
        title = stringResource(R.string.settings_lyrics_provider),
        subtitle = stringResource(R.string.settings_lyrics_provider_desc),
        icon = Icons.Rounded.Lyrics,
        onDismiss = onDismiss,
        scrollable = true,
    ) {
        ExpressiveSegmentedGroup {
            providers.forEachIndexed { index, provider ->
                ExpressiveSegmentedOptionRow(
                    selected = provider == current,
                    position = groupPositionFor(index, providers.size),
                    title = provider.title,
                    subtitle = provider.subtitle,
                    badge = if (provider == LyricsProvider.AUTO) "Auto" else null,
                    onClick = { onSelect(provider) },
                )
            }
        }
    }
}

@Composable
internal fun LyricsAutoHideDialog(
    currentSeconds: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = remember { listOf(0) + (2..10).toList() }
    ExpressiveModalSheet(
        title = stringResource(R.string.set_lyrics_autohide_title),
        subtitle = stringResource(R.string.set_lyrics_autohide_desc),
        icon = Icons.Rounded.Timer,
        onDismiss = onDismiss,
        scrollable = true,
    ) {
        ExpressiveSegmentedGroup {
            options.forEachIndexed { index, seconds ->
                val label = if (seconds == 0) {
                    stringResource(R.string.set_lyrics_autohide_never)
                } else {
                    stringResource(R.string.set_lyrics_autohide_seconds, seconds)
                }
                ExpressiveSegmentedOptionRow(
                    selected = currentSeconds == seconds,
                    position = groupPositionFor(index, options.size),
                    title = label,
                    onClick = { onSelect(seconds) },
                )
            }
        }
    }
}

@Composable
internal fun RecommendationSourceDialog(
    current: RecommendationSource,
    spotifyConnected: Boolean,
    onSelect: (RecommendationSource) -> Unit,
    onDismiss: () -> Unit,
) {
    val sources = RecommendationSource.entries
    ExpressiveModalSheet(
        title = stringResource(R.string.settings_recommendations_title),
        subtitle = stringResource(R.string.settings_recommendations_dialog_desc),
        icon = Icons.Rounded.AutoAwesome,
        onDismiss = onDismiss,
    ) {
        ExpressiveSegmentedGroup {
            sources.forEachIndexed { index, source ->
                val needsSpotify = source == RecommendationSource.SPOTIFY && !spotifyConnected
                ExpressiveSegmentedOptionRow(
                    selected = source == current,
                    position = groupPositionFor(index, sources.size),
                    title = stringResource(source.titleRes),
                    subtitle = if (needsSpotify) {
                        stringResource(R.string.settings_recommendations_connect_first)
                    } else {
                        stringResource(source.subtitleRes)
                    },
                    icon = if (source == RecommendationSource.SPOTIFY) Icons.Rounded.GraphicEq else Icons.Rounded.PlayCircle,
                    enabled = !needsSpotify,
                    onClick = { if (!needsSpotify) onSelect(source) },
                )
            }
        }
    }
}

@Composable
internal fun StatsProviderDialog(
    current: com.orvimusic.guru.ui.home.HomeStatsSource,
    lastFmConnected: Boolean,
    lastFmUsername: String,
    listenBrainzConnected: Boolean,
    listenBrainzUsername: String,
    libreFmConnected: Boolean,
    libreFmUsername: String,
    onSelect: (com.orvimusic.guru.ui.home.HomeStatsSource) -> Unit,
    onDismiss: () -> Unit,
) {
    val textContext = LocalContext.current
    val options = listOf(
        Triple(
            com.orvimusic.guru.ui.home.HomeStatsSource.LOCAL,
            true,
            "Plays recorded on this device",
        ),
        Triple(
            com.orvimusic.guru.ui.home.HomeStatsSource.LAST_FM,
            lastFmConnected,
            if (lastFmConnected) textContext.getString(R.string.set_scrobbler_connected, lastFmUsername) else "Connect Last.fm below to use",
        ),
        Triple(
            com.orvimusic.guru.ui.home.HomeStatsSource.LISTENBRAINZ,
            listenBrainzConnected,
            if (listenBrainzConnected) textContext.getString(R.string.set_scrobbler_connected, listenBrainzUsername) else "Connect ListenBrainz below to use",
        ),
        Triple(
            com.orvimusic.guru.ui.home.HomeStatsSource.LIBREFM,
            libreFmConnected,
            if (libreFmConnected) textContext.getString(R.string.set_scrobbler_connected, libreFmUsername) else "Connect Libre.fm below to use",
        ),
    )

    ExpressiveModalSheet(
        title = textContext.getString(R.string.set_stats_provider),
        subtitle = textContext.getString(R.string.set_stats_source_sub),
        icon = Icons.Rounded.BarChart,
        onDismiss = onDismiss,
    ) {
        ExpressiveSegmentedGroup {
            options.forEachIndexed { index, (source, enabled, subtitle) ->
                ExpressiveSegmentedOptionRow(
                    selected = source == current,
                    position = groupPositionFor(index, options.size),
                    title = source.label,
                    subtitle = subtitle,
                    enabled = enabled,
                    onClick = { if (enabled) onSelect(source) },
                )
            }
        }
    }
}

@Composable
internal fun TranslationLanguageDialog(
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = remember { Locale.getDefault() }
    val languages = remember { TRANSLATION_LANGUAGES }
    val totalCount = 1 + languages.size

    ExpressiveModalSheet(
        title = stringResource(R.string.set_translation_language_title),
        subtitle = stringResource(R.string.set_translation_language_desc),
        icon = Icons.Rounded.Translate,
        onDismiss = onDismiss,
        scrollable = true,
    ) {
        ExpressiveSegmentedGroup {
            ExpressiveSegmentedOptionRow(
                selected = current.isBlank(),
                position = groupPositionFor(0, totalCount),
                title = stringResource(R.string.set_translation_language_app),
                onClick = { onSelect("") },
            )
            languages.forEachIndexed { index, language ->
                ExpressiveSegmentedOptionRow(
                    selected = current.equals(language.code, ignoreCase = true),
                    position = groupPositionFor(index + 1, totalCount),
                    title = translationLanguageName(language.code, locale),
                    onClick = { onSelect(language.code) },
                )
            }
        }
    }
}

/**
 * Modal style-selector dialog modeled after Resonix's player slider style chooser.
 * Allows choosing between Default (Material You), Wavy (fluid multi-layer waves),
 * and Waveform (Samsung One UI 6 waveform slider).
 *
 * Previews are live and interactive: users can scrub and test each slider style
 * directly in its card before applying their selection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SeekbarStyleDialog(
    current: SeekbarStyle,
    onSelect: (SeekbarStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedStyle by remember(current) { mutableStateOf(current) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    ExpressiveModalSheet(
        title = stringResource(R.string.settings_seekbar_style),
        icon = Icons.Rounded.Waves,
        onDismiss = onDismiss,
        scrollable = true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            @Composable
            fun Card(style: SeekbarStyle, modifier: Modifier) {
                SeekbarStyleLiveCard(
                    style = style,
                    title = stringResource(style.labelRes()),
                    selected = selectedStyle == style,
                    onSelect = { selectedStyle = style },
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                    tertiaryColor = tertiaryColor,
                    modifier = modifier,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(SeekbarStyle.DEFAULT, Modifier.weight(1f))
                Card(SeekbarStyle.WAVY, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(SeekbarStyle.WAVEFORM, Modifier.weight(1f))
                Card(SeekbarStyle.MINIMAL, Modifier.weight(1f))
            }
            Card(SeekbarStyle.MATERIAL_EXPRESSIVE, Modifier.fillMaxWidth())

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.common_cancel),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Button(
                    onClick = {
                        onSelect(selectedStyle)
                        onDismiss()
                    },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.common_apply),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

internal fun SeekbarStyle.labelRes() = when (this) {
    SeekbarStyle.DEFAULT -> R.string.settings_seekbar_style_default
    SeekbarStyle.WAVY -> R.string.settings_seekbar_style_wavy
    SeekbarStyle.WAVEFORM -> R.string.settings_seekbar_style_waveform
    SeekbarStyle.MATERIAL_EXPRESSIVE -> R.string.settings_seekbar_style_expressive
    SeekbarStyle.MINIMAL -> R.string.settings_seekbar_style_minimal
}

@Composable
private fun SeekbarStyleLiveCard(
    style: SeekbarStyle,
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    modifier: Modifier = Modifier,
) {
    val styleSelected = selected
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    val borderWidth = if (selected) 2.dp else 1.dp
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
    } else {
        MaterialTheme.colorScheme.floatingSegment
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(SkinCornerShape(20.dp))
            .border(borderWidth, borderColor, SkinCornerShape(20.dp))
            .semantics { this.selected = styleSelected }
            .background(containerColor)
            .clickable(onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (style) {
                SeekbarStyle.MATERIAL_EXPRESSIVE, SeekbarStyle.MINIMAL -> {
                    val interaction = remember { MutableInteractionSource() }
                    val dragging by interaction.collectIsDraggedAsState()
                    var progress by remember { mutableFloatStateOf(0.48f) }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        PlainSeekTrack(
                            style, { progress }, dragging, primaryColor,
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
                            Modifier.fillMaxSize(),
                        )
                        LiquidSlider(
                            value = progress,
                            onValueChange = { progress = it; onSelect() },
                            externalTrack = true,
                            interactionSource = interaction,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                SeekbarStyle.DEFAULT -> {
                    LiveDefaultSeekbarPreview(
                        onSelect = onSelect,
                        primaryColor = primaryColor,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    )
                }
                SeekbarStyle.WAVY -> {
                    LiveWavySeekbarPreview(
                        onSelect = onSelect,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        tertiaryColor = tertiaryColor,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    )
                }
                SeekbarStyle.WAVEFORM -> {
                    LiveWaveformSeekbarPreview(
                        onSelect = onSelect,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        tertiaryColor = tertiaryColor,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun LiveDefaultSeekbarPreview(
    onSelect: () -> Unit,
    primaryColor: Color,
    modifier: Modifier = Modifier,
) {
    var fraction by remember { mutableFloatStateOf(0.48f) }
    LiquidSlider(
        value = fraction,
        progress = { fraction },
        onValueChange = {
            onSelect()
            fraction = it
        },
        colors = androidx.compose.material3.SliderDefaults.colors(activeTrackColor = primaryColor),
        modifier = modifier,
    )
}

@Composable
private fun LiveWavySeekbarPreview(
    onSelect: () -> Unit,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    modifier: Modifier = Modifier,
) {
    var fraction by remember { mutableFloatStateOf(0.52f) }
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onSelect()
                    if (size.width > 0) {
                        fraction = (offset.x / size.width).coerceIn(0f, 1f)
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onSelect()
                        isDragging = true
                        if (size.width > 0) {
                            fraction = (offset.x / size.width).coerceIn(0f, 1f)
                        }
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { _, dragAmount ->
                        if (size.width > 0) {
                            fraction = (fraction + dragAmount / size.width).coerceIn(0f, 1f)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        WavyProgressTrack(
            fraction = { fraction },
            isPlaying = true,
            dragging = isDragging,
            isTranslucent = false,
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            tertiaryColor = tertiaryColor,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun LiveWaveformSeekbarPreview(
    onSelect: () -> Unit,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    modifier: Modifier = Modifier,
) {
    var fraction by remember { mutableFloatStateOf(0.50f) }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        WaveformSlider(
            value = fraction,
            valueRange = 0f..1f,
            onValueChange = {
                onSelect()
                fraction = it
            },
            onValueChangeFinished = {},
            isPlaying = true,
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            tertiaryColor = tertiaryColor,
            isTranslucent = false,
            trackHeight = 44.dp,
            enabled = true,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun NowPlayingBackgroundDialog(
    current: com.orvimusic.guru.data.local.NowPlayingBackgroundStyle,
    onSelect: (com.orvimusic.guru.data.local.NowPlayingBackgroundStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val textContext = LocalContext.current
    val styles = com.orvimusic.guru.data.local.NowPlayingBackgroundStyle.entries

    ExpressiveModalSheet(
        title = textContext.getString(R.string.set_bg_style),
        icon = Icons.Rounded.Palette,
        onDismiss = onDismiss,
        scrollable = true,
    ) {
        ExpressiveSegmentedGroup {
            styles.forEachIndexed { index, style ->
                val styleIcon = when (style) {
                    com.orvimusic.guru.data.local.NowPlayingBackgroundStyle.FLUID -> Icons.Rounded.Waves
                    com.orvimusic.guru.data.local.NowPlayingBackgroundStyle.STATIC_BLUR -> Icons.Rounded.FilterTiltShift
                    com.orvimusic.guru.data.local.NowPlayingBackgroundStyle.MONET_DYNAMIC -> Icons.Rounded.AutoAwesome
                    com.orvimusic.guru.data.local.NowPlayingBackgroundStyle.SOLID -> Icons.Rounded.Contrast
                    com.orvimusic.guru.data.local.NowPlayingBackgroundStyle.MONET_COLORS -> Icons.Rounded.Palette
                }
                ExpressiveSegmentedOptionRow(
                    selected = current == style,
                    position = groupPositionFor(index, styles.size),
                    title = style.title,
                    subtitle = style.subtitle,
                    icon = styleIcon,
                    badge = if (style == com.orvimusic.guru.data.local.NowPlayingBackgroundStyle.MONET_COLORS) "Dark" else null,
                    onClick = { onSelect(style) },
                )
            }
        }
    }
}

@Composable
internal fun NowPlayingMonetDialog(
    currentMode: com.orvimusic.guru.data.local.NowPlayingMonetMode,
    currentHex: String,
    onSelectMode: (com.orvimusic.guru.data.local.NowPlayingMonetMode) -> Unit,
    onSelectCustomHex: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val textContext = LocalContext.current
    val modes = com.orvimusic.guru.data.local.NowPlayingMonetMode.entries

    ExpressiveModalSheet(
        title = textContext.getString(R.string.set_monet_color),
        icon = Icons.Rounded.Colorize,
        onDismiss = onDismiss,
        scrollable = true,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ExpressiveSegmentedGroup {
                modes.forEachIndexed { index, mode ->
                    val modeIcon = when (mode) {
                        com.orvimusic.guru.data.local.NowPlayingMonetMode.ARTWORK -> Icons.Rounded.Album
                        com.orvimusic.guru.data.local.NowPlayingMonetMode.WALLPAPER -> Icons.Rounded.Android
                        com.orvimusic.guru.data.local.NowPlayingMonetMode.CUSTOM -> Icons.Rounded.Palette
                    }
                    ExpressiveSegmentedOptionRow(
                        selected = currentMode == mode,
                        position = groupPositionFor(index, modes.size),
                        title = mode.title,
                        subtitle = mode.subtitle,
                        icon = modeIcon,
                        onClick = { onSelectMode(mode) },
                    )
                }
            }

            Surface(
                shape = SkinCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        textContext.getString(R.string.set_monet_color_presets),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ACCENT_PRESETS.take(3).forEach { preset ->
                            ColorTile(
                                label = preset.name,
                                selected = currentMode == com.orvimusic.guru.data.local.NowPlayingMonetMode.CUSTOM &&
                                    currentHex.equals(preset.hex, ignoreCase = true),
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectCustomHex(preset.hex) },
                            ) {
                                PaletteTilePreview(preset.hex)
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ACCENT_PRESETS.drop(3).forEach { preset ->
                            ColorTile(
                                label = preset.name,
                                selected = currentMode == com.orvimusic.guru.data.local.NowPlayingMonetMode.CUSTOM &&
                                    currentHex.equals(preset.hex, ignoreCase = true),
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectCustomHex(preset.hex) },
                            ) {
                                PaletteTilePreview(preset.hex)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text(stringResource(R.string.common_done), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun NowPlayingDesignDialog(
    current: com.orvimusic.guru.data.local.NowPlayingDesign,
    onSelect: (com.orvimusic.guru.data.local.NowPlayingDesign) -> Unit,
    onDismiss: () -> Unit,
) {
    val textContext = LocalContext.current
    val ios = com.orvimusic.guru.ui.theme.LocalIosTheme.current
    val designs = com.orvimusic.guru.data.local.NowPlayingDesign.entries.filter { it.visibleIn(ios) }

    ExpressiveModalSheet(
        title = textContext.getString(R.string.set_player_design),
        icon = Icons.Rounded.Dashboard,
        onDismiss = onDismiss,
        scrollable = true,
    ) {
        ExpressiveSegmentedGroup {
            designs.forEachIndexed { index, design ->
                val designIcon = when (design) {
                    com.orvimusic.guru.data.local.NowPlayingDesign.IOS -> Icons.Rounded.PlayArrow
                    com.orvimusic.guru.data.local.NowPlayingDesign.CLASSIC -> Icons.Rounded.PlayCircle
                    com.orvimusic.guru.data.local.NowPlayingDesign.ORBIT -> Icons.Rounded.FilterTiltShift
                    com.orvimusic.guru.data.local.NowPlayingDesign.MOSAIC -> Icons.Rounded.Dashboard
                    com.orvimusic.guru.data.local.NowPlayingDesign.FOCUS -> Icons.Rounded.GraphicEq
                    com.orvimusic.guru.data.local.NowPlayingDesign.GALLERY -> Icons.Rounded.Apps
                    com.orvimusic.guru.data.local.NowPlayingDesign.APPLE_MUSIC -> Icons.Rounded.Album
                    com.orvimusic.guru.data.local.NowPlayingDesign.SOUNDCLOUD -> Icons.Rounded.Waves
                    com.orvimusic.guru.data.local.NowPlayingDesign.MINIMAL -> Icons.Rounded.PlayArrow
                }
                ExpressiveSegmentedOptionRow(
                    selected = current == design,
                    position = groupPositionFor(index, designs.size),
                    title = design.title,
                    subtitle = design.subtitle,
                    icon = designIcon,
                    onClick = { onSelect(design) },
                )
            }
        }
    }
}
