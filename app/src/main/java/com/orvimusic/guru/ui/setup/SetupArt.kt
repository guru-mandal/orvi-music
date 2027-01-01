@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.orvimusic.guru.ui.setup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orvimusic.guru.R
import com.orvimusic.guru.ui.common.expressivePressScale
import com.orvimusic.guru.ui.common.launchBrandVisible
import com.orvimusic.guru.ui.player.rememberPlayerReduceMotion
import com.orvimusic.guru.ui.theme.LocalRenderingPolicy
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Both faces ship with the app under the SIL Open Font License.
internal val DisplayFont = FontFamily(
    Font(
        R.font.bricolage_grotesque,
        FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800), FontVariation.Setting("opsz", 72f)),
    ),
)
private val AccentFont = FontFamily(Font(R.font.fraunces_400_italic, FontWeight.Normal, FontStyle.Italic))

private const val Tau = (2 * PI).toFloat()

@Composable
internal fun setupMotion() = LocalRenderingPolicy.current.decorativeMotion && !rememberPlayerReduceMotion()

/** A looping 0..2π clock, or a still zero when motion is reduced. Read it in draw scopes only. */
@Composable
internal fun rememberPhase(millis: Int): State<Float> =
    if (setupMotion()) {
        rememberInfiniteTransition(label = "setup").animateFloat(
            0f, Tau, infiniteRepeatable(tween(millis, easing = LinearEasing)), label = "phase",
        )
    } else remember { mutableFloatStateOf(0f) }

/** Headline in the display face; words wrapped in *asterisks* switch to the italic accent. */
@Composable
internal fun Headline(text: String, modifier: Modifier = Modifier, size: TextUnit = 40.sp, align: TextAlign = TextAlign.Start) {
    val colors = MaterialTheme.colorScheme
    val styled = remember(text, colors) {
        buildAnnotatedString {
            val accent = SpanStyle(
                brush = Brush.linearGradient(listOf(colors.primary, colors.tertiary)),
                fontFamily = AccentFont,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Normal,
            )
            text.split('*').forEachIndexed { i, part ->
                if (i % 2 == 1) withStyle(accent) { append(part) } else append(part)
            }
        }
    }
    Text(
        styled,
        modifier.semantics { heading() },
        color = colors.onBackground,
        textAlign = align,
        style = MaterialTheme.typography.displaySmall.copy(
            fontFamily = DisplayFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = size,
            lineHeight = size * 1.1f,
            letterSpacing = (-0.5).sp,
        ),
    )
}

@Composable
internal fun PageHeader(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Headline(title, Modifier.reveal(0))
        Spacer(Modifier.height(12.dp))
        Text(
            subtitle,
            Modifier.reveal(1),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A page that centres when it fits and scrolls when it doesn't (landscape, large fonts). */
@Composable
internal fun ScrollPage(content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

@Composable
internal fun Modifier.glass(selected: Boolean = false, corner: Int = 24): Modifier {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(corner.dp)
    val fill by animateColorAsState(
        if (selected) colors.primaryContainer.copy(alpha = .72f) else colors.surfaceContainerHigh.copy(alpha = .66f),
        label = "glass",
    )
    return clip(shape).background(fill)
        .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.onSurface.copy(alpha = .1f), shape)
}

/** Squish and tick on press. The ripple only stands in when motion is off. */
@Composable
internal fun Modifier.tap(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val motion = setupMotion()
    val base = if (motion) expressivePressScale(source, .95f) else this
    return base.clickable(source, if (motion) null else LocalIndication.current, enabled, role = role) {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        onClick()
    }
}

/** Staggered spring entrance. Waits for the launch splash so the first page isn't animated unseen. */
@Composable
internal fun Modifier.reveal(order: Int): Modifier {
    val motion = setupMotion()
    val held = launchBrandVisible()
    var shown by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (motion && !shown) 0f else 1f) }
    LaunchedEffect(held) {
        if (held) return@LaunchedEffect
        shown = true
        if (progress.value < 1f) {
            delay(order * 60L)
            progress.animateTo(1f, spring(.72f, 240f))
        }
    }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 36.dp.toPx()
    }
}

/** A ring and a spray of little waveform bars the moment something is picked. */
@Composable
internal fun Modifier.burst(selected: Boolean): Modifier {
    val motion = setupMotion()
    val color = MaterialTheme.colorScheme.primary
    val progress = remember { Animatable(1f) }
    var was by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        val picked = selected && !was
        was = selected
        if (picked && motion) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(560, easing = LinearOutSlowInEasing))
        }
    }
    return drawWithContent {
        drawContent()
        val p = progress.value
        if (p < 1f) {
            val radius = size.minDimension * (.3f + .42f * p)
            drawCircle(color.copy(alpha = 1f - p), radius, style = Stroke(4.dp.toPx() * (1f - p)))
            repeat(12) { i ->
                val ray = Offset(cos(i * Tau / 12), sin(i * Tau / 12))
                drawLine(
                    color.copy(alpha = 1f - p), center + ray * radius, center + ray * (radius * (1.12f + .1f * (i % 3))),
                    5.dp.toPx() * (1f - p) + 1f, StrokeCap.Round,
                )
            }
        }
    }
}

// Orvi Music official APK icon colors: Coral-Pink, Electric Violet, Bright Cyan, Pure White arc.
internal val OrviCoral = Color(0xFFFF2E5B)
internal val OrviViolet = Color(0xFFA855F7)
internal val OrviCyan = Color(0xFF22D3EE)
internal val OrviArcWhite = Color(0xFFF8FAFC)

// Three equalizer bars matching assets/icon.png inside a 108×108 viewport (xCenter, halfHeight, color).
private data class OrviBarSpec(val x: Float, val halfHeight: Float, val color: Color)
private val OrviLogoBars = listOf(
    OrviBarSpec(40f, 10f, OrviCoral),
    OrviBarSpec(54f, 18.5f, OrviViolet),
    OrviBarSpec(68f, 11.5f, OrviCyan),
)

/**
 * The Orvi Music APK icon as a living animation:
 * - White open outer ring sweeps in on intro and subtly breathes
 * - Coral-pink dot pops in at the arc gap and pulses with the beat
 * - Coral, violet, and cyan equalizer bars grow in staggered, breathe with [energy], and bounce on [beat]
 */
@Composable
internal fun WaveLogo(modifier: Modifier, energy: Float = 1f, beat: Any = Unit, intro: Boolean = false) {
    val motion = setupMotion()
    val held = launchBrandVisible()
    val arcReveal = remember { Animatable(if (motion && intro) 0f else 1f) }
    val dotPop = remember { Animatable(if (motion && intro) 0f else 1f) }
    val grow = remember { List(OrviLogoBars.size) { Animatable(if (motion && intro) 0f else 1f) } }
    LaunchedEffect(held) {
        if (!held) {
            launch { arcReveal.animateTo(1f, tween(680, easing = FastOutSlowInEasing)) }
            launch {
                delay(240L)
                dotPop.animateTo(1f, spring(.42f, 240f))
            }
            grow.forEachIndexed { i, bar ->
                launch {
                    delay(120L + i * 110L)
                    bar.animateTo(1f, spring(.45f, 220f))
                }
            }
        }
    }
    val kick = remember { Animatable(0f) }
    LaunchedEffect(beat) {
        if (motion) {
            kick.snapTo(1f)
            kick.animateTo(0f, spring(.35f, 260f))
        }
    }
    val phase = rememberPhase(2400)
    val glowPhase = rememberPhase(4200)
    Canvas(modifier) {
        val unit = size.minDimension / 108f
        val origin = Offset((size.width - 108f * unit) / 2f, (size.height - 108f * unit) / 2f)
        translate(origin.x, origin.y) {
            val c = Offset(54f * unit, 54f * unit)
            val ringRadius = 35f * unit
            val arcStroke = 7.4f * unit

            // Soft obsidian-violet & coral breathing aura behind the icon
            val glowAlpha = (.18f + (if (motion) .08f * energy.coerceAtMost(2f) * (0.5f + 0.5f * sin(glowPhase.value)) else 0f)).coerceIn(0f, .42f)
            if (glowAlpha > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(OrviViolet.copy(alpha = glowAlpha), OrviCoral.copy(alpha = glowAlpha * 0.45f), Color.Transparent),
                        center = c,
                        radius = 52f * unit,
                    ),
                    radius = 52f * unit,
                    center = c,
                )
            }

            // Outer white open ring sweeping smoothly from bottom-right gap around counterclockwise
            val wobble = if (motion) 4f * sin(phase.value * 0.5f) else 0f
            val sweep = -(296f * arcReveal.value)
            if (kotlin.math.abs(sweep) > 1f) {
                drawArc(
                    color = OrviArcWhite,
                    startAngle = -56f + wobble,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(c.x - ringRadius, c.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = arcStroke, cap = StrokeCap.Round),
                )
            }

            // Coral-pink pulsing dot perched at the upper-right arc gap
            val dotAngle = (-36f + wobble) * (PI / 180.0)
            val dotDist = 37.5f * unit
            val dotCenter = Offset(c.x + (dotDist * cos(dotAngle)).toFloat(), c.y + (dotDist * sin(dotAngle)).toFloat())
            val dotPulse = if (motion) 1f + .10f * energy.coerceAtMost(1.8f) * sin(phase.value + 0.9f) + .22f * kick.value else 1f
            val dotRadius = 6.2f * unit * dotPop.value * dotPulse
            if (dotRadius > 0.5f) {
                drawCircle(OrviCoral.copy(alpha = .28f * dotPop.value), radius = dotRadius * 1.55f, center = dotCenter)
                drawCircle(OrviCoral, radius = dotRadius, center = dotCenter)
            }

            // Three rounded equalizer bars (Coral, Violet, Cyan)
            val barWidth = 7.6f * unit
            OrviLogoBars.forEachIndexed { i, bar ->
                val breathe = if (motion) .18f * energy * sin(phase.value + i * 1.75f) else 0f
                val jump = kick.value * when (i) {
                    1 -> .36f
                    0 -> .22f
                    else -> -.16f
                }
                val half = max(barWidth / 2f, bar.halfHeight * unit * grow[i].value * (1f + breathe + jump))
                val x = bar.x * unit
                drawRoundRect(
                    color = bar.color,
                    topLeft = Offset(x - barWidth / 2f, c.y - half),
                    size = Size(barWidth, half * 2f),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
            }
        }
    }
}

/** Three slow pools of theme colour that trade places as the steps advance. */
@Composable
internal fun Aurora(step: Int) {
    val colors = MaterialTheme.colorScheme
    val hues = listOf(colors.primary, colors.tertiary, colors.secondary)
    val spec = tween<Color>(900)
    val first = animateColorAsState(hues[step % 3], spec, label = "aurora a")
    val second = animateColorAsState(hues[(step + 1) % 3], spec, label = "aurora b")
    val third = animateColorAsState(hues[(step + 2) % 3], spec, label = "aurora c")
    val turn = animateFloatAsState(
        step * 1.1f, if (setupMotion()) spring(1f, 30f) else snap(), label = "aurora turn",
    )
    val drift = rememberPhase(22_000)
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val radius = size.maxDimension * .5f
            val pools = listOf(first.value to .34f, second.value to .24f, third.value to .2f).map { (color, alpha) ->
                Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), Offset.Zero, radius)
            }
            onDrawBehind {
                pools.forEachIndexed { i, pool ->
                    val angle = drift.value + turn.value + i * Tau / 3
                    translate(size.width * (.5f + .48f * cos(angle)), size.height * (.45f + .42f * sin(angle))) {
                        drawCircle(pool, radius, Offset.Zero)
                    }
                }
            }
        },
    )
}
