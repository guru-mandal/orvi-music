package com.orvimusic.guru.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot
import com.google.android.material.color.utilities.TonalPalette
import com.google.android.material.color.utilities.Variant
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Builds Material Design 3 color schemes using the SchemeNeutral (reduced-chroma)
 * dynamic theming architecture from SleepTracker, tuned to deeply muted, dark obsidian
 * tones while preserving 100% cover art direction and contrast accessibility.
 */
object Md3SchemeBuilder {

    private val mdc = MaterialDynamicColors()

    // Deep obsidian dark surfaces (standard dark mode)
    private val DarkBackground = Color(0xFF0C0C0E)
    private val DarkSurface = Color(0xFF0C0C0E)
    private val DarkSurfaceDim = Color(0xFF0C0C0E)
    private val DarkSurfaceContainerLowest = Color(0xFF070709)
    private val DarkSurfaceContainerLow = Color(0xFF111113)
    private val DarkSurfaceContainer = Color(0xFF161619)
    private val DarkSurfaceContainerHigh = Color(0xFF1C1C20)
    private val DarkSurfaceContainerHighest = Color(0xFF232328)
    private val DarkSurfaceVariant = Color(0xFF1E1E23)
    private val DarkSurfaceBright = Color(0xFF2A2A30)

    // AMOLED tokens matching SleepTracker (deep true black)
    private val AmoledBlack = Color(0xFF000000)
    private val AmoledSurfaceContainerLow = Color(0xFF070707)
    private val AmoledSurfaceContainer = Color(0xFF0D0D0D)
    private val AmoledSurfaceContainerHigh = Color(0xFF141414)
    private val AmoledSurfaceContainerHighest = Color(0xFF1A1A1A)
    private val AmoledSurfaceVariant = Color(0xFF141414)
    private val AmoledSurfaceBright = Color(0xFF222222)

    private fun parseColor(hex: String, fallback: Int = 0xFFE03030.toInt()): Int {
        val clean = hex.trim()
        val formatted = if (clean.startsWith("#")) clean else "#$clean"
        return runCatching { android.graphics.Color.parseColor(formatted) }.getOrDefault(fallback)
    }

    /** Extracts just the hue (0-360) from a hex color. */
    fun hueOf(hex: String): Int {
        val clean = hex.removePrefix("#")
        if (clean.length < 6) return 0
        val rgb = clean.take(6).toIntOrNull(16) ?: return 0
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        if (max == min) return 0
        val d = max - min
        val h = when (max) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f))
            g -> ((b - r) / d + 2f)
            else -> ((r - g) / d + 4f)
        } / 6f
        return (h * 360f).roundToInt().let { ((it % 360) + 360) % 360 }
    }

    /** HSL saturation (0-1) of a hex colour; 0 for anything unparseable. */
    private fun saturationOf(hex: String): Float {
        val rgb = hex.removePrefix("#").take(6).toIntOrNull(16) ?: return 0f
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val span = 1f - abs(max + min - 1f)
        return if (span <= 0f) 0f else (max - min) / span
    }

    /** True for grey/black/white seeds: their hue is meaningless ([hueOf] gives 0, red). */
    fun isAchromatic(hex: String): Boolean = saturationOf(hex) < 0.1f

    private fun DynamicScheme.toComposeColorScheme(useLegacyColors: Boolean = false): ColorScheme {
        return if (this.isDark) {
            val bg = if (useLegacyColors) Color(mdc.background().getArgb(this)) else DarkBackground
            val surf = if (useLegacyColors) Color(mdc.surface().getArgb(this)) else DarkSurface
            val surfDim = if (useLegacyColors) Color(mdc.surfaceDim().getArgb(this)) else DarkSurfaceDim
            val surfBright = if (useLegacyColors) Color(mdc.surfaceBright().getArgb(this)) else DarkSurfaceBright
            val surfContainerLowest = if (useLegacyColors) Color(mdc.surfaceContainerLowest().getArgb(this)) else DarkSurfaceContainerLowest
            val surfContainerLow = if (useLegacyColors) Color(mdc.surfaceContainerLow().getArgb(this)) else DarkSurfaceContainerLow
            val surfContainer = if (useLegacyColors) Color(mdc.surfaceContainer().getArgb(this)) else DarkSurfaceContainer
            val surfContainerHigh = if (useLegacyColors) Color(mdc.surfaceContainerHigh().getArgb(this)) else DarkSurfaceContainerHigh
            val surfContainerHighest = if (useLegacyColors) Color(mdc.surfaceContainerHighest().getArgb(this)) else DarkSurfaceContainerHighest
            val surfVariant = if (useLegacyColors) Color(mdc.surfaceVariant().getArgb(this)) else DarkSurfaceVariant
            ColorScheme(
                primary = Color(mdc.primary().getArgb(this)),
                onPrimary = Color(mdc.onPrimary().getArgb(this)),
                primaryContainer = Color(mdc.primaryContainer().getArgb(this)),
                onPrimaryContainer = Color(mdc.onPrimaryContainer().getArgb(this)),
                inversePrimary = Color(mdc.inversePrimary().getArgb(this)),
                secondary = Color(mdc.secondary().getArgb(this)),
                onSecondary = Color(mdc.onSecondary().getArgb(this)),
                secondaryContainer = Color(mdc.secondaryContainer().getArgb(this)),
                onSecondaryContainer = Color(mdc.onSecondaryContainer().getArgb(this)),
                tertiary = Color(mdc.tertiary().getArgb(this)),
                onTertiary = Color(mdc.onTertiary().getArgb(this)),
                tertiaryContainer = Color(mdc.tertiaryContainer().getArgb(this)),
                onTertiaryContainer = Color(mdc.onTertiaryContainer().getArgb(this)),
                background = bg,
                onBackground = Color(mdc.onBackground().getArgb(this)),
                surface = surf,
                onSurface = Color(mdc.onSurface().getArgb(this)),
                surfaceVariant = surfVariant,
                onSurfaceVariant = Color(mdc.onSurfaceVariant().getArgb(this)),
                surfaceTint = Color(mdc.primary().getArgb(this)),
                inverseSurface = Color(mdc.inverseSurface().getArgb(this)),
                inverseOnSurface = Color(mdc.inverseOnSurface().getArgb(this)),
                error = Color(mdc.error().getArgb(this)),
                onError = Color(mdc.onError().getArgb(this)),
                errorContainer = Color(mdc.errorContainer().getArgb(this)),
                onErrorContainer = Color(mdc.onErrorContainer().getArgb(this)),
                outline = Color(mdc.outline().getArgb(this)),
                outlineVariant = Color(mdc.outlineVariant().getArgb(this)),
                scrim = Color.Black,
                surfaceBright = surfBright,
                surfaceContainer = surfContainer,
                surfaceContainerHigh = surfContainerHigh,
                surfaceContainerHighest = surfContainerHighest,
                surfaceContainerLow = surfContainerLow,
                surfaceContainerLowest = surfContainerLowest,
                surfaceDim = surfDim,
            )
        } else {
            ColorScheme(
                primary = Color(mdc.primary().getArgb(this)),
                onPrimary = Color(mdc.onPrimary().getArgb(this)),
                primaryContainer = Color(mdc.primaryContainer().getArgb(this)),
                onPrimaryContainer = Color(mdc.onPrimaryContainer().getArgb(this)),
                inversePrimary = Color(mdc.inversePrimary().getArgb(this)),
                secondary = Color(mdc.secondary().getArgb(this)),
                onSecondary = Color(mdc.onSecondary().getArgb(this)),
                secondaryContainer = Color(mdc.secondaryContainer().getArgb(this)),
                onSecondaryContainer = Color(mdc.onSecondaryContainer().getArgb(this)),
                tertiary = Color(mdc.tertiary().getArgb(this)),
                onTertiary = Color(mdc.onTertiary().getArgb(this)),
                tertiaryContainer = Color(mdc.tertiaryContainer().getArgb(this)),
                onTertiaryContainer = Color(mdc.onTertiaryContainer().getArgb(this)),
                background = Color(mdc.background().getArgb(this)),
                onBackground = Color(mdc.onBackground().getArgb(this)),
                surface = Color(mdc.surface().getArgb(this)),
                onSurface = Color(mdc.onSurface().getArgb(this)),
                surfaceVariant = Color(mdc.surfaceVariant().getArgb(this)),
                onSurfaceVariant = Color(mdc.onSurfaceVariant().getArgb(this)),
                surfaceTint = Color(mdc.primary().getArgb(this)),
                inverseSurface = Color(mdc.inverseSurface().getArgb(this)),
                inverseOnSurface = Color(mdc.inverseOnSurface().getArgb(this)),
                error = Color(mdc.error().getArgb(this)),
                onError = Color(mdc.onError().getArgb(this)),
                errorContainer = Color(mdc.errorContainer().getArgb(this)),
                onErrorContainer = Color(mdc.onErrorContainer().getArgb(this)),
                outline = Color(mdc.outline().getArgb(this)),
                outlineVariant = Color(mdc.outlineVariant().getArgb(this)),
                scrim = Color.Black,
                surfaceBright = Color(mdc.surfaceBright().getArgb(this)),
                surfaceContainer = Color(mdc.surfaceContainer().getArgb(this)),
                surfaceContainerHigh = Color(mdc.surfaceContainerHigh().getArgb(this)),
                surfaceContainerHighest = Color(mdc.surfaceContainerHighest().getArgb(this)),
                surfaceContainerLow = Color(mdc.surfaceContainerLow().getArgb(this)),
                surfaceContainerLowest = Color(mdc.surfaceContainerLowest().getArgb(this)),
                surfaceDim = Color(mdc.surfaceDim().getArgb(this)),
            )
        }
    }

    private fun generateDynamicScheme(
        seedHex: String,
        isDark: Boolean,
    ): DynamicScheme {
        val argb = parseColor(seedHex)
        if (isAchromatic(seedHex)) {
            val greyHct = Hct.fromInt(argb)
            return DynamicScheme(
                greyHct, Variant.NEUTRAL, isDark, 0.0,
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
            )
        }
        val hct = Hct.fromInt(argb)
        val baseScheme = SchemeTonalSpot(hct, isDark, 0.0)
        val priChroma = hct.chroma.coerceIn(16.0, 48.0)
        val priPalette = TonalPalette.fromHueAndChroma(hct.hue, priChroma)

        return DynamicScheme(
            baseScheme.sourceColorHct,
            baseScheme.variant,
            baseScheme.isDark,
            baseScheme.contrastLevel,
            priPalette,
            baseScheme.secondaryPalette,
            baseScheme.tertiaryPalette,
            baseScheme.neutralPalette,
            baseScheme.neutralVariantPalette,
        )
    }

    fun applyDarkSurfaces(scheme: ColorScheme): ColorScheme = scheme.copy(
        background = DarkBackground,
        surface = DarkSurface,
        surfaceDim = DarkSurfaceDim,
        surfaceContainerLowest = DarkSurfaceContainerLowest,
        surfaceContainerLow = DarkSurfaceContainerLow,
        surfaceContainer = DarkSurfaceContainer,
        surfaceContainerHigh = DarkSurfaceContainerHigh,
        surfaceContainerHighest = DarkSurfaceContainerHighest,
        surfaceVariant = DarkSurfaceVariant,
        surfaceBright = DarkSurfaceBright,
    )

    fun applyAmoledTheme(scheme: ColorScheme): ColorScheme = scheme.copy(
        background = AmoledBlack,
        surface = AmoledBlack,
        surfaceDim = AmoledBlack,
        surfaceContainerLowest = AmoledBlack,
        surfaceContainerLow = lerp(scheme.surfaceContainerLow, AmoledBlack, 0.72f),
        surfaceContainer = lerp(scheme.surfaceContainer, AmoledBlack, 0.56f),
        surfaceContainerHigh = lerp(scheme.surfaceContainerHigh, AmoledBlack, 0.40f),
        surfaceContainerHighest = lerp(scheme.surfaceContainerHighest, AmoledBlack, 0.25f),
        surfaceVariant = lerp(scheme.surfaceVariant, AmoledBlack, 0.50f),
        surfaceBright = lerp(scheme.surfaceBright, AmoledBlack, 0.40f),
    )

    /**
     * (dark, light) schemes for now-playing artwork using a single major dominant color.
     */
    fun buildArtworkSchemes(
        seed: String,
        @Suppress("UNUSED_PARAMETER") second: String? = null,
        amoled: Boolean,
        useLegacyColors: Boolean = false,
    ): Pair<ColorScheme, ColorScheme> {
        val darkScheme = generateDynamicScheme(seed, isDark = true).toComposeColorScheme(useLegacyColors).let {
            if (amoled) applyAmoledTheme(it) else it
        }
        val lightScheme = generateDynamicScheme(seed, isDark = false).toComposeColorScheme(useLegacyColors)
        return darkScheme to lightScheme
    }

    /** Full dynamic dark scheme, seeded from [hex]. */
    @Suppress("UNUSED_PARAMETER")
    fun buildScheme(hex: String, amoled: Boolean, liquidGlass: Boolean = false, useLegacyColors: Boolean = false): ColorScheme =
        buildDarkScheme(hex, amoled, liquidGlass, useLegacyColors)

    /** Dark scheme, seeded from [hex]. */
    @Suppress("UNUSED_PARAMETER")
    fun buildDarkScheme(hex: String, amoled: Boolean, liquidGlass: Boolean = false, useLegacyColors: Boolean = false): ColorScheme {
        val darkScheme = generateDynamicScheme(hex, isDark = true).toComposeColorScheme(useLegacyColors)
        return if (amoled) applyAmoledTheme(darkScheme) else darkScheme
    }

    /** Full dynamic light scheme, seeded from [hex]. */
    @Suppress("UNUSED_PARAMETER")
    fun buildLightScheme(hex: String, liquidGlass: Boolean = false): ColorScheme =
        generateDynamicScheme(hex, isDark = false).toComposeColorScheme()

    /** Pure grayscale dark scheme. */
    @Suppress("UNUSED_PARAMETER")
    fun buildMonochromeScheme(amoled: Boolean, liquidGlass: Boolean = false, useLegacyColors: Boolean = false): ColorScheme =
        buildMonochromeDarkScheme(amoled, liquidGlass, useLegacyColors)

    /** Pure grayscale dark scheme. */
    @Suppress("UNUSED_PARAMETER")
    fun buildMonochromeDarkScheme(amoled: Boolean, liquidGlass: Boolean = false, useLegacyColors: Boolean = false): ColorScheme =
        buildDarkScheme("#777777", amoled, liquidGlass, useLegacyColors)

    /** Pure grayscale light scheme. */
    @Suppress("UNUSED_PARAMETER")
    fun buildMonochromeLightScheme(liquidGlass: Boolean = false): ColorScheme =
        buildLightScheme("#777777", liquidGlass)

    /**
     * OrviMusic Signature Dark Scheme built directly from the official app icon palette:
     * Obsidian Midnight (#090A12), Electric Violet (#A855F7), Bright Cyan (#22D3EE),
     * and Neon Coral-Pink (#FF2E5B).
     */
    fun buildOrviMusicDarkScheme(
        amoled: Boolean,
        @Suppress("UNUSED_PARAMETER") liquidGlass: Boolean = false,
        useLegacyColors: Boolean = false,
    ): ColorScheme {
        val brandViolet = Color(0xFFA855F7)
        val brandCyan = Color(0xFF22D3EE)
        val brandCoral = Color(0xFFFF2E5B)
        val obsidianBg = Color(0xFF090A12)
        val obsidianSurface = Color(0xFF110E1F)

        val backgroundCol = if (amoled) Color.Black else obsidianBg
        val surfaceCol = if (amoled) Color.Black else obsidianSurface
        val surfaceLowCol = if (amoled) Color.Black else Color(0xFF0D0B18)
        val surfaceLowestCol = if (amoled) Color.Black else Color(0xFF06060C)

        return darkColorScheme(
            primary = brandViolet,
            onPrimary = Color.White,
            primaryContainer = Color(0xFF3B1E66),
            onPrimaryContainer = Color(0xFFEDE9FE),

            secondary = brandCyan,
            onSecondary = Color(0xFF062029),
            secondaryContainer = Color(0xFF0F3A4A),
            onSecondaryContainer = Color(0xFFCFFAFE),

            tertiary = brandCoral,
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFF4E1226),
            onTertiaryContainer = Color(0xFFFFD6E0),

            error = Color(0xFFFFB4AB),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            onError = Color(0xFF690005),

            background = backgroundCol,
            onBackground = Color(0xFFF3F1FF),
            surface = surfaceCol,
            onSurface = Color(0xFFF3F1FF),
            surfaceContainer = if (amoled) AmoledSurfaceContainer else Color(0xFF161129),
            surfaceContainerHigh = if (amoled) AmoledSurfaceContainerHigh else Color(0xFF1E1736),
            surfaceContainerHighest = if (amoled) AmoledSurfaceContainerHighest else Color(0xFF281E47),
            surfaceContainerLow = surfaceLowCol,
            surfaceContainerLowest = surfaceLowestCol,
            surfaceVariant = if (amoled) AmoledSurfaceVariant else Color(0xFF221A3B),
            onSurfaceVariant = Color(0xFFC4BBD9),

            outline = Color(0xFF564978),
            outlineVariant = Color(0xFF2C2345),

            inverseSurface = Color(0xFFF3F1FF),
            inverseOnSurface = obsidianBg,
            inversePrimary = Color(0xFF7C3AED),
            scrim = Color.Black,
        )
    }

    /**
     * OrviMusic Signature Light Scheme built from the official app icon palette.
     */
    fun buildOrviMusicLightScheme(@Suppress("UNUSED_PARAMETER") liquidGlass: Boolean = false): ColorScheme {
        val brandViolet = Color(0xFFA855F7)
        val obsidian = Color(0xFF090A12)

        return lightColorScheme(
            primary = Color(0xFF7C3AED),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEDE9FE),
            onPrimaryContainer = Color(0xFF2E1065),

            secondary = Color(0xFF0891B2),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFCFFAFE),
            onSecondaryContainer = Color(0xFF083344),

            tertiary = Color(0xFFE11D48),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFFE4E6),
            onTertiaryContainer = Color(0xFF4C0519),

            error = Color(0xFFBA1A1A),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            onError = Color.White,

            background = Color(0xFFF8F7FF),
            onBackground = obsidian,
            surface = Color(0xFFF8F7FF),
            onSurface = obsidian,
            surfaceContainer = Color(0xFFEEEAF9),
            surfaceContainerHigh = Color(0xFFE5DFF6),
            surfaceContainerHighest = Color(0xFFDBD3F2),
            surfaceContainerLow = Color(0xFFF3F0FC),
            surfaceContainerLowest = Color.White,
            surfaceVariant = Color(0xFFE4DEF5),
            onSurfaceVariant = Color(0xFF4A4063),

            outline = Color(0xFF7F739E),
            outlineVariant = Color(0xFFCFC6E6),

            inverseSurface = obsidian,
            inverseOnSurface = Color(0xFFF3F1FF),
            inversePrimary = brandViolet,
            scrim = Color.Black,
        )
    }

    /**
     * Classic Orvi Music Dot-Matrix Dark Scheme (inspired by the original orvi-music-v2):
     * Pure Black (#000000), matte charcoal surfaces (#0E0E11 / #18181D), crisp borders (#27272E),
     * and Nothing Red (#D71921).
     */
    fun buildDotMatrixDarkScheme(): ColorScheme {
        val nothingRed = Color(0xFFD71921)
        val dotSurface = Color(0xFF0E0E11)
        val dotElevated = Color(0xFF18181D)
        val dotBorder = Color(0xFF27272E)

        return darkColorScheme(
            primary = nothingRed,
            onPrimary = Color.White,
            primaryContainer = Color(0xFF3A0A0D),
            onPrimaryContainer = Color(0xFFFFDADE),

            secondary = Color.White,
            onSecondary = Color.Black,
            secondaryContainer = Color(0xFF1F1F26),
            onSecondaryContainer = Color.White,

            tertiary = Color(0xFFFF2E37),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFF2C0D10),
            onTertiaryContainer = Color(0xFFFFDADE),

            error = Color(0xFFFF5252),
            errorContainer = Color(0xFF4A0D10),
            onErrorContainer = Color(0xFFFFDADE),
            onError = Color.White,

            background = Color.Black,
            onBackground = Color.White,
            surface = dotSurface,
            onSurface = Color.White,
            surfaceContainer = dotSurface,
            surfaceContainerHigh = dotElevated,
            surfaceContainerHighest = Color(0xFF222229),
            surfaceContainerLow = Color(0xFF08080A),
            surfaceContainerLowest = Color.Black,
            surfaceVariant = dotElevated,
            onSurfaceVariant = Color(0xFF8E8E98),

            outline = dotBorder,
            outlineVariant = Color(0xFF1F1F26),

            inverseSurface = Color.White,
            inverseOnSurface = Color.Black,
            inversePrimary = nothingRed,
            scrim = Color.Black,
        )
    }

    /**
     * Classic Orvi Music Dot-Matrix Light Scheme (#FFFFFF, #D4D4DE & #D71921).
     */
    fun buildDotMatrixLightScheme(): ColorScheme {
        val nothingRed = Color(0xFFD71921)
        val dotBlack = Color(0xFF0A0A0C)

        return lightColorScheme(
            primary = nothingRed,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFE5E7),
            onPrimaryContainer = Color(0xFF4A0508),

            secondary = dotBlack,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFEAEAF0),
            onSecondaryContainer = dotBlack,

            tertiary = nothingRed,
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFFE5E7),
            onTertiaryContainer = Color(0xFF4A0508),

            error = Color(0xFFBA1A1A),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            onError = Color.White,

            background = Color.White,
            onBackground = dotBlack,
            surface = Color(0xFFF7F7FA),
            onSurface = dotBlack,
            surfaceContainer = Color(0xFFF0F0F5),
            surfaceContainerHigh = Color(0xFFE8E8EF),
            surfaceContainerHighest = Color(0xFFDFDFE8),
            surfaceContainerLow = Color(0xFFFAFAFC),
            surfaceContainerLowest = Color.White,
            surfaceVariant = Color(0xFFEAEAF0),
            onSurfaceVariant = Color(0xFF5A5A64),

            outline = Color(0xFFD4D4DE),
            outlineVariant = Color(0xFFE3E3EC),

            inverseSurface = dotBlack,
            inverseOnSurface = Color.White,
            inversePrimary = nothingRed,
            scrim = Color.Black,
        )
    }

    /**
     * OrviTune Studio Dark Scheme: warm carbon (#0C0A09 / #161210), Studio Gold (#F59E0B),
     * Copper (#FB923C), and Hi-Res Emerald (#10B981).
     */
    fun buildOrviTuneDarkScheme(): ColorScheme {
        val studioGold = Color(0xFFF59E0B)
        val studioEmerald = Color(0xFF10B981)
        val studioCopper = Color(0xFFFB923C)
        val carbonBg = Color(0xFF0C0A09)
        val carbonSurface = Color(0xFF161210)

        return darkColorScheme(
            primary = studioGold,
            onPrimary = Color(0xFF1C1102),
            primaryContainer = Color(0xFF3E2808),
            onPrimaryContainer = Color(0xFFFEF3C7),

            secondary = studioEmerald,
            onSecondary = Color(0xFF032117),
            secondaryContainer = Color(0xFF0B3A2C),
            onSecondaryContainer = Color(0xFFD1FAE5),

            tertiary = studioCopper,
            onTertiary = Color(0xFF281103),
            tertiaryContainer = Color(0xFF42210C),
            onTertiaryContainer = Color(0xFFFFEDD5),

            error = Color(0xFFFFB4AB),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            onError = Color(0xFF690005),

            background = carbonBg,
            onBackground = Color(0xFFFAF6F0),
            surface = carbonSurface,
            onSurface = Color(0xFFFAF6F0),
            surfaceContainer = Color(0xFF1B1612),
            surfaceContainerHigh = Color(0xFF241D17),
            surfaceContainerHighest = Color(0xFF2F251E),
            surfaceContainerLow = Color(0xFF110E0C),
            surfaceContainerLowest = Color(0xFF080706),
            surfaceVariant = Color(0xFF261F19),
            onSurfaceVariant = Color(0xFFCDBFA8),

            outline = Color(0xFF66533D),
            outlineVariant = Color(0xFF382D22),

            inverseSurface = Color(0xFFFAF6F0),
            inverseOnSurface = carbonBg,
            inversePrimary = Color(0xFFB45309),
            scrim = Color.Black,
        )
    }

    /**
     * OrviTune Studio Light Scheme: warm ivory, deep amber (#B45309), and emerald (#047857).
     */
    fun buildOrviTuneLightScheme(): ColorScheme {
        val carbonBg = Color(0xFF161210)
        return lightColorScheme(
            primary = Color(0xFFB45309),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFEF3C7),
            onPrimaryContainer = Color(0xFF451A03),

            secondary = Color(0xFF047857),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFD1FAE5),
            onSecondaryContainer = Color(0xFF022C22),

            tertiary = Color(0xFFC2410C),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFFEDD5),
            onTertiaryContainer = Color(0xFF431407),

            error = Color(0xFFBA1A1A),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            onError = Color.White,

            background = Color(0xFFFFFBF5),
            onBackground = carbonBg,
            surface = Color(0xFFFFFBF5),
            onSurface = carbonBg,
            surfaceContainer = Color(0xFFF5EFE6),
            surfaceContainerHigh = Color(0xFFECE4D8),
            surfaceContainerHighest = Color(0xFFE3D9CA),
            surfaceContainerLow = Color(0xFFFAF5EE),
            surfaceContainerLowest = Color.White,
            surfaceVariant = Color(0xFFECE4D8),
            onSurfaceVariant = Color(0xFF574A3A),

            outline = Color(0xFF8C7A62),
            outlineVariant = Color(0xFFD8CCB9),

            inverseSurface = carbonBg,
            inverseOnSurface = Color(0xFFFAF6F0),
            inversePrimary = Color(0xFFF59E0B),
            scrim = Color.Black,
        )
    }

    internal fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb) / minOf(la, lb)
    }
}

/** Kept for readability at call sites that only care about hue distance. */
internal fun hueDelta(a: Int, b: Int): Int = abs(a - b).let { minOf(it, 360 - it) }
