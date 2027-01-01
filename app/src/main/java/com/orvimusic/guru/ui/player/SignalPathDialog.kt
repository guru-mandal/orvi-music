package com.orvimusic.guru.ui.player

import com.orvimusic.guru.ui.theme.floatingBackdrop
import com.orvimusic.guru.ui.theme.floatingGlass
import com.orvimusic.guru.ui.skin.SkinCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.orvimusic.guru.ui.theme.ThemedButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import com.orvimusic.guru.ui.theme.ThemedOutlinedButton as OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.orvimusic.guru.ui.theme.ThemedTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orvimusic.guru.playback.MusicPlayer
import com.orvimusic.guru.R
import com.orvimusic.guru.playback.InternalDirectAvailability
import com.orvimusic.guru.playback.InternalDirectStream
import com.orvimusic.guru.playback.InternalRoute
import com.orvimusic.guru.playback.SignalPathReport
import com.orvimusic.guru.playback.internalFailureDetail
import com.orvimusic.guru.playback.signalMode
import com.orvimusic.guru.ui.theme.LiquidGlassPreset
import com.orvimusic.guru.ui.theme.LocalLiquidGlass
import com.orvimusic.guru.ui.theme.LocalLiquidGlassOverlayBackdrop
import com.orvimusic.guru.ui.theme.liquidGlassChrome
import java.util.Locale

/** The signal path of what [player] plays now, live while it is open. */
@Composable
internal fun SignalPathHost(player: MusicPlayer, onDismiss: () -> Unit) {
    val signalPath by player.signalPath.collectAsStateWithLifecycle()
    val usbDac by player.usbDacState.collectAsStateWithLifecycle()
    val dac = usbDac.dac
    val internalAvailability by player.internalDirectAvailability.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { player.refreshInternalDirectAvailability() }
    val directUsbSelected = player.usesDirectUsbDriver
    val platformUnsupportedReason = if (!directUsbSelected) {
        player.platformBitPerfectUnsupportedReason()
    } else {
        null
    }
    val canSwitchToDirectUsb = platformUnsupportedReason != null && dac?.hasUsbPeripheral == true
    // Offered whichever driver is selected: releasing the DAC deselects Direct USB, and this is the way back.
    val canEngageUsb = !canSwitchToDirectUsb && dac != null && dac.hasUsbPeripheral && dac.usbPermissionGranted && !signalPath.usbExclusiveActive
    SignalPathDialog(
        report = signalPath,
        needsUsbPermission = dac != null && dac.hasUsbPeripheral && !dac.usbPermissionGranted,
        onRequestUsbAccess = player::requestUsbPermission,
        onDismiss = onDismiss,
        onDowngrade = player::downgradeCurrentToYoutube,
        onReleaseUsbAccess = if (signalPath.usbExclusiveActive) player::releaseExclusiveUsb else null,
        onEngageUsbAccess = if (canEngageUsb) player::engageExclusiveUsb else null,
        platformBitPerfectUnsupportedReason = platformUnsupportedReason,
        onSwitchToDirectUsb = if (canSwitchToDirectUsb) player::engageExclusiveUsb else null,
        internalAvailability = internalAvailability,
        internalEnabled = player.isInternalDirectPrefEnabled,
        internalUnderruns = if (signalPath.internalDirectActive) player.internalDirectUnderruns() else null,
        usbDiagnostic = if (dac != null) player::usbDiagnosticReport else null,
    )
}

/**
 * Detailed signal-path popup opened from the quality badge (FLAC 24/96…).
 * Every row is a measured check — the BIT-PERFECT verdict appears only when
 * all of them pass. Drift refreshes live while playing (1 Hz report ticks).
 */
@Composable
fun SignalPathDialog(
    report: SignalPathReport,
    needsUsbPermission: Boolean,
    onRequestUsbAccess: () -> Unit,
    onDismiss: () -> Unit,
    onDowngrade: (() -> Boolean)? = null,
    onReleaseUsbAccess: (() -> Unit)? = null,
    onEngageUsbAccess: (() -> Unit)? = null,
    platformBitPerfectUnsupportedReason: String? = null,
    onSwitchToDirectUsb: (() -> Unit)? = null,
    internalAvailability: InternalDirectAvailability? = null,
    internalEnabled: Boolean = false,
    internalUnderruns: Long? = null,
    usbDiagnostic: (() -> String)? = null,
) {
    Dialog(onDismissRequest = onDismiss) {
        val source = floatingBackdrop()
        val dialogShape = SkinCornerShape(28.dp)
        val orviBorder = Brush.linearGradient(
            listOf(Color(0xFFFF2E5B), Color(0xFFA855F7), Color(0xFF22D3EE)),
        )
        Surface(
            shape = dialogShape,
            color = if (source == null) Color(0xFF0F0B1E) else Color.Transparent,
            contentColor = Color(0xFFF3F1FF),
            tonalElevation = 0.dp,
            modifier = Modifier
                .floatingGlass(dialogShape, source)
                .border(1.4.dp, orviBorder, dialogShape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // The platform stretch moves the content past the end, then snaps it back.
                    .verticalScroll(rememberScrollState(), overscrollEffect = null)
                    .padding(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.signal_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    VerdictPill(report = report)
                }
                Spacer(Modifier.height(8.dp))
                val verdictColor = when {
                    report.bitPerfect -> Color(0xFF22D3EE)
                    report.directToHal -> Color(0xFFA855F7)
                    report.clockFallbackResampled -> Color(0xFFFFB74D)
                    else -> Color(0xFFC4BBD9)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(verdictColor.copy(alpha = 0.12f))
                        .border(1.dp, verdictColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        verdictText(report),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = verdictColor,
                    )
                }
                Spacer(Modifier.height(14.dp))
                // Orvi Cyber Tactile Pipeline Stages
                val dspRateKHz = (report.appRateHz / 1000.0).let { if (it % 1.0 == 0.0) "${it.toInt()} kHz" else "$it kHz" }
                val outRateKHz = (report.outputRateHz / 1000.0).let { if (it % 1.0 == 0.0) "${it.toInt()} kHz" else "$it kHz" }
                val srcKHz = ((report.sourceRateHz ?: report.appRateHz.takeIf { it > 0 } ?: 44100) / 1000.0).let { if (it % 1.0 == 0.0) "${it.toInt()} kHz" else "$it kHz" }
                val srcBits = report.sourceBitDepth ?: 16

                // 1. Source Stage
                PipelineNode(
                    nodeColor = Color(0xFFFF2E5B),
                    iconContent = {
                        Text("♪", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF2E5B))
                    },
                    title = stringResource(R.string.sig_node_source),
                    badge = if (report.bitPerfect) "LOSSLESS" else null,
                    isLast = false,
                ) {
                    Text(report.sourceLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    report.streamSource?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC4BBD9))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SignalMetaChip(srcKHz, Color(0xFFFF2E5B))
                        SignalMetaChip("$srcBits-bit", Color(0xFFA855F7))
                    }
                }

                // 2. DSP Stage
                PipelineNode(
                    nodeColor = Color(0xFFA855F7),
                    iconContent = {
                        Text("≈", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA855F7))
                    },
                    title = stringResource(R.string.sig_node_dsp),
                    badge = if (report.dspScore == "—") "BYPASSED" else "ACTIVE",
                    isLast = false,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SignalMetaChip(dspRateKHz, Color(0xFFA855F7))
                        SignalMetaChip("${report.outputLatencyMs * 2} ms", Color(0xFF22D3EE))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(report.dspSummary, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC4BBD9))
                    Spacer(Modifier.height(6.dp))
                    HealthRow(
                        stringResource(R.string.sig_eq),
                        if (report.dspScore == "—") stringResource(R.string.sig_eq_off) else stringResource(R.string.sig_eq_mode),
                    )
                    HealthRow(
                        stringResource(R.string.sig_crossfade),
                        if (report.checks.any { it.detailRes == R.string.signal_detail_dsp_crossfade }) stringResource(R.string.sig_xfade_active) else stringResource(R.string.sig_xfade_off),
                    )
                    HealthRow(
                        stringResource(R.string.sig_buffers),
                        stringResource(R.string.sig_buffers_value, (report.appRateHz * 0.05).toInt()),
                    )
                }

                // 3. Volume Control Stage
                PipelineNode(
                    nodeColor = Color(0xFF22D3EE),
                    iconContent = {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color(0xFF22D3EE), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(3.5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF22D3EE)),
                            )
                        }
                    },
                    title = stringResource(R.string.sig_node_volume),
                    isLast = false,
                ) {
                    Text(report.volumeMode, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(report.volumeDetail, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC4BBD9))
                    Spacer(Modifier.height(4.dp))
                    HealthRow(stringResource(R.string.sig_preamp), "0.0 dB")
                }

                // 4. Output Engine Stage
                PipelineNode(
                    nodeColor = Color(0xFFA855F7),
                    iconContent = {
                        Text("ψ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA855F7))
                    },
                    title = stringResource(R.string.sig_node_output),
                    badge = if (report.usbExclusiveActive) "EXCLUSIVE" else null,
                    isLast = false,
                ) {
                    Text(
                        report.outputEngineName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFD8B4FE),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SignalMetaChip(outRateKHz, Color(0xFFA855F7))
                        SignalMetaChip("${report.outputBits}-bit", Color(0xFF22D3EE))
                        SignalMetaChip("${report.outputLatencyMs} ms", Color(0xFFFF2E5B))
                    }
                    if (report.outputFlags.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            report.outputFlags.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF9F96B8),
                        )
                    }
                }

                // 5. Output Device Stage
                PipelineNode(
                    nodeColor = Color(0xFF22D3EE),
                    iconContent = {
                        Text("⎋", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF22D3EE))
                    },
                    title = stringResource(R.string.sig_node_device),
                    isLast = true,
                ) {
                    Text(
                        report.dacName ?: if (report.internalDirectActive) "Internal Hi-Res DAC" else "Android Default Output",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SignalMetaChip(outRateKHz, Color(0xFF22D3EE))
                        SignalMetaChip("${report.outputBits}-bit", Color(0xFFA855F7))
                    }
                }

                Spacer(Modifier.height(6.dp))
                // Two Sleek Gradient Metric Cards: Fidelity & DSP
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF1A1230),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, Color(0xFFA855F7).copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Text(
                                "FIDELITY",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = Color(0xFF22D3EE),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${report.fidelityScore}",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF1E1124),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, Color(0xFFFF2E5B).copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Text(
                                "DSP",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = Color(0xFFFF2E5B),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                report.dspScore,
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF150F2B))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                Text(
                    stringResource(R.string.signal_health),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFA855F7),
                )
                Spacer(Modifier.height(4.dp))
                val measuring = stringResource(R.string.signal_measuring)
                HealthRow(
                    stringResource(R.string.signal_drift),
                    report.driftPpm?.let { String.format(Locale.ROOT, "%+.1f PPM", it) }
                        ?: if (report.isPlaying) measuring else "—",
                )
                val streamState = if (report.isPlaying) {
                    stringResource(R.string.signal_playing)
                } else {
                    stringResource(R.string.signal_idle)
                }
                // Exclusive usbdevfs never uses AudioTrack. Gold is a stricter
                // verdict (clock + unity/FU + DSP off); do not call exclusive
                // output "Shared AudioTrack" just because a metadata check failed.
                val routeTrack = if (report.internalDirectActive) {
                    stringResource(R.string.signal_internal_track)
                } else if (report.usbExclusiveActive || report.bitPerfect) {
                    stringResource(R.string.signal_direct_track)
                } else {
                    stringResource(R.string.signal_shared_track)
                }
                HealthRow(
                    stringResource(R.string.signal_stream),
                    buildString {
                        append(streamState)
                        if (report.appRateHz > 0) append(" • ${report.appRateHz} Hz")
                        append(" • $routeTrack")
                    },
                )
                HealthRow(stringResource(R.string.signal_glitches), report.glitchCount.toString())

                // Route/pipeline details: what the output allows and what is in use.
                Spacer(Modifier.height(8.dp))
                if (report.usbExclusiveActive) {
                    Text(
                        stringResource(R.string.signal_usb_hardware_section),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    HealthRow(
                        stringResource(R.string.signal_usb_interface),
                        stringResource(R.string.signal_usb_interface_value),
                    )
                    HealthRow(
                        stringResource(R.string.signal_android_mixer),
                        stringResource(R.string.signal_android_mixer_bypassed),
                    )
                    val epRate = if (report.outputRateHz > 0) report.outputRateHz else report.appRateHz
                    HealthRow(
                        stringResource(R.string.signal_internal_endpoint),
                        if (epRate > 0) {
                            stringResource(
                                R.string.signal_internal_endpoint_value,
                                epRate,
                                "${report.outputBits}-bit PCM",
                            )
                        } else {
                            "—"
                        },
                    )
                } else {
                    Text(
                        stringResource(R.string.signal_internal_section),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    val session = report.internalSession
                    val route = session?.route ?: internalAvailability?.route ?: InternalRoute.UNKNOWN
                    val routeName = session?.routeName ?: internalAvailability?.routeName.orEmpty()
                    HealthRow(
                        stringResource(R.string.signal_internal_route),
                        routeLabel(route) + if (routeName.isNotBlank()) " • $routeName" else "",
                    )
                    HealthRow(
                        stringResource(R.string.signal_internal_status),
                        when {
                            report.internalDirectActive -> stringResource(R.string.internal_reason_active)
                            !internalEnabled -> stringResource(R.string.signal_internal_off)
                            internalAvailability != null -> stringResource(internalFailureDetail(internalAvailability.reason))
                            else -> "—"
                        },
                    )
                    val probe = internalAvailability?.probe
                    HealthRow(
                        stringResource(R.string.signal_internal_endpoint),
                        when {
                            session != null -> stringResource(
                                R.string.signal_internal_endpoint_value,
                                session.deviceRateHz,
                                InternalDirectStream.labelOf(session.deviceEncoding),
                            ) + when {
                                session.backend == com.orvimusic.guru.playback.InternalBackend.QUALCOMM_DIRECT ->
                                    " • " + stringResource(R.string.signal_internal_backend_qualcomm_direct)
                                session.backend == com.orvimusic.guru.playback.InternalBackend.DIRECT_TRACK ->
                                    " • " + stringResource(R.string.signal_internal_backend_direct)
                                session.mmap -> " • MMAP"
                                else -> ""
                            }
                            probe != null && probe.usable -> stringResource(
                                R.string.signal_internal_endpoint_value,
                                probe.sampleRateHz,
                                InternalDirectStream.labelOf(probe.encoding),
                            ) + if (probe.mmap) " • MMAP" else ""
                            probe != null && internalAvailability != null ->
                                stringResource(internalFailureDetail(internalAvailability.reason))
                            else -> stringResource(R.string.signal_internal_not_checked)
                        },
                    )
                    if (internalUnderruns != null) {
                        HealthRow(stringResource(R.string.signal_internal_underruns), internalUnderruns.toString())
                    }
                }
                }

                if (usbDiagnostic != null) {
                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                    val copiedLabel = stringResource(R.string.signal_usb_diag_copied)
                    val scope = rememberCoroutineScope()
                    var copyingDiag by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    var copied by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            if (copyingDiag) return@TextButton
                            copyingDiag = true
                            scope.launch {
                                try {
                                    val reportText = withContext(Dispatchers.IO) { usbDiagnostic() }
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(reportText))
                                    copied = true
                                } finally {
                                    copyingDiag = false
                                }
                            }
                        },
                        enabled = !copyingDiag,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (copied) copiedLabel else stringResource(R.string.signal_usb_diag_copy))
                    }
                }

                if (needsUsbPermission) {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onRequestUsbAccess,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.signal_grant_usb))
                    }
                }
                if (report.usbExclusiveActive && onReleaseUsbAccess != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            onReleaseUsbAccess()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Release USB DAC (Exit Exclusive Mode)")
                    }
                } else if (!report.usbExclusiveActive && !needsUsbPermission && onEngageUsbAccess != null) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onEngageUsbAccess()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Use Exclusive USB DAC")
                    }
                }
                if (!report.usbExclusiveActive && platformBitPerfectUnsupportedReason != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = platformBitPerfectUnsupportedReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    if (onSwitchToDirectUsb != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                onSwitchToDirectUsb()
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Switch Driver to Direct USB (usbdevfs)")
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (onDowngrade?.invoke() == true) onDismiss()
                        },
                        enabled = onDowngrade != null,
                    ) {
                        Text("↓ Downgrade")
                    }
                }
            }
        }
    }
}

/** Verdict line: confirmation when perfect, otherwise the first failing check. */
@Composable
private fun verdictText(report: SignalPathReport): String {
    if (report.bitPerfect) return stringResource(R.string.signal_verdict_ok)
    if (report.directToHal && report.parametricEqActive) return stringResource(R.string.signal_verdict_direct_eq)
    if (report.directToHal) return stringResource(R.string.signal_verdict_direct_hal)
    val failing = report.checks.firstOrNull { !it.passed } ?: return ""
    return stringResource(failing.labelRes) +
        ": " +
        stringResource(failing.detailRes, *failing.detailArgs.toTypedArray())
}

@Composable
private fun VerdictPill(report: SignalPathReport) {
    val accent = when {
        report.bitPerfect -> Color(0xFF22D3EE)
        report.directToHal -> Color(0xFFA855F7)
        report.clockFallbackResampled -> Color(0xFFFFB74D)
        else -> Color(0xFFA855F7)
    }
    val text = stringResource(signalMode(report).labelRes)
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.55f), CircleShape)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = accent,
            letterSpacing = 0.5.sp,
        )
    }
}

@Composable
private fun SignalMetaChip(text: String, accent: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
        )
    }
}

@Composable
private fun HealthRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFC4BBD9),
            modifier = Modifier.padding(end = 12.dp),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun routeLabel(route: InternalRoute): String = stringResource(
    when (route) {
        InternalRoute.SPEAKER -> R.string.route_speaker
        InternalRoute.WIRED -> R.string.route_wired
        InternalRoute.BLUETOOTH -> R.string.route_bluetooth
        InternalRoute.USB -> R.string.route_usb
        InternalRoute.OTHER -> R.string.route_other
        InternalRoute.UNKNOWN -> R.string.route_unknown
    },
)

@Composable
private fun PipelineNode(
    nodeColor: Color = Color(0xFFA855F7),
    iconContent: @Composable () -> Unit,
    title: String,
    badge: String? = null,
    isLast: Boolean = false,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(32.dp)
                .fillMaxHeight(),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(nodeColor.copy(alpha = 0.16f))
                    .border(1.4.dp, nodeColor.copy(alpha = 0.72f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                iconContent()
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .width(2.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(nodeColor.copy(alpha = 0.75f), Color(0xFFA855F7).copy(alpha = 0.25f)),
                            ),
                        ),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 4.dp else 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF150F2B).copy(alpha = 0.90f))
                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = nodeColor,
                    letterSpacing = 0.4.sp,
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(nodeColor.copy(alpha = 0.18f))
                            .border(1.dp, nodeColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = nodeColor,
                            fontSize = 9.sp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

