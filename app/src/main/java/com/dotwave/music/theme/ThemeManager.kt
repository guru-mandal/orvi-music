package com.dotwave.music.theme
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.card.MaterialCardView
import com.dotwave.music.R

data class OttTheme(
    val id: String,
    val name: String,
    val tagline: String,
    val bgColor: Int,
    val surfaceColor: Int,
    val elevatedColor: Int,
    val strokeColor: Int,
    val accentColor: Int,
    val accentEndColor: Int,
    val secondaryColor: Int,
    val mutedTextColor: Int,
    val primaryTextColor: Int = Color.WHITE,
    val isLight: Boolean = false
)

object ThemeManager {

    const val PREFS_NAME = "nexplay_settings"
    const val KEY_THEME = "app_theme_id"

    val themes = listOf(
        OttTheme(
            id = "aurora_jio",
            name = "JioHotstar",
            tagline = "Midnight Navy • Electric Blue & Magenta",
            bgColor = Color.parseColor("#060914"),
            surfaceColor = Color.parseColor("#10162B"),
            elevatedColor = Color.parseColor("#17203D"),
            strokeColor = Color.parseColor("#26345C"),
            accentColor = Color.parseColor("#2563EB"),
            accentEndColor = Color.parseColor("#DB2777"),
            secondaryColor = Color.parseColor("#F59E0B"),
            mutedTextColor = Color.parseColor("#8F9BB8")
        ),
        OttTheme(
            id = "material_light",
            name = "Material Light",
            tagline = "Material You Light • Crisp Ivory & Indigo",
            bgColor = Color.parseColor("#F4F6FB"),
            surfaceColor = Color.parseColor("#FFFFFF"),
            elevatedColor = Color.parseColor("#E9EEF9"),
            strokeColor = Color.parseColor("#D4DDEC"),
            accentColor = Color.parseColor("#4F46E5"),
            accentEndColor = Color.parseColor("#7C3AED"),
            secondaryColor = Color.parseColor("#D97706"),
            mutedTextColor = Color.parseColor("#5C667E"),
            primaryTextColor = Color.parseColor("#0F172A"),
            isLight = true
        ),
        OttTheme(
            id = "material_you",
            name = "Material Dark",
            tagline = "Material 3 • Dynamic Slate & Lavender",
            bgColor = Color.parseColor("#0E1117"),
            surfaceColor = Color.parseColor("#171C26"),
            elevatedColor = Color.parseColor("#212836"),
            strokeColor = Color.parseColor("#313B52"),
            accentColor = Color.parseColor("#6366F1"),
            accentEndColor = Color.parseColor("#A855F7"),
            secondaryColor = Color.parseColor("#FBBF24"),
            mutedTextColor = Color.parseColor("#94A3B8")
        ),
        OttTheme(
            id = "obsidian_crimson",
            name = "Netflix Noir",
            tagline = "Cinema Black • Crimson & IMAX Gold",
            bgColor = Color.parseColor("#08080E"),
            surfaceColor = Color.parseColor("#141420"),
            elevatedColor = Color.parseColor("#1D1D2D"),
            strokeColor = Color.parseColor("#2D2D42"),
            accentColor = Color.parseColor("#E50914"),
            accentEndColor = Color.parseColor("#B91C1C"),
            secondaryColor = Color.parseColor("#E5A93B"),
            mutedTextColor = Color.parseColor("#9A9AB0")
        ),
        OttTheme(
            id = "prime_sapphire",
            name = "Prime Video",
            tagline = "Deep Sapphire • Ocean Cyan Glow",
            bgColor = Color.parseColor("#060B12"),
            surfaceColor = Color.parseColor("#0F1826"),
            elevatedColor = Color.parseColor("#162338"),
            strokeColor = Color.parseColor("#233754"),
            accentColor = Color.parseColor("#00A8E1"),
            accentEndColor = Color.parseColor("#0284C7"),
            secondaryColor = Color.parseColor("#38BDF8"),
            mutedTextColor = Color.parseColor("#8CA3BF")
        ),
        OttTheme(
            id = "apple_minimal",
            name = "Apple TV+",
            tagline = "Studio Graphite • Crisp Blue & Silver",
            bgColor = Color.parseColor("#09090B"),
            surfaceColor = Color.parseColor("#141418"),
            elevatedColor = Color.parseColor("#1F1F26"),
            strokeColor = Color.parseColor("#32323D"),
            accentColor = Color.parseColor("#0A84FF"),
            accentEndColor = Color.parseColor("#5E5CE6"),
            secondaryColor = Color.parseColor("#F59E0B"),
            mutedTextColor = Color.parseColor("#A1A1AA")
        ),
        OttTheme(
            id = "glass_frost",
            name = "Glassmorphism",
            tagline = "Frosted Crystal • Luminous Aurora & Ice",
            bgColor = Color.parseColor("#07122B"),
            surfaceColor = Color.parseColor("#4D1E376B"),
            elevatedColor = Color.parseColor("#78284988"),
            strokeColor = Color.parseColor("#66FFFFFF"),
            accentColor = Color.parseColor("#38BDF8"),
            accentEndColor = Color.parseColor("#A78BFA"),
            secondaryColor = Color.parseColor("#E0F2FE"),
            mutedTextColor = Color.parseColor("#C7D8F5")
        ),
        OttTheme(
            id = "amoled_pure",
            name = "AMOLED Ice",
            tagline = "Pure Black • Ice Cyan Accent",
            bgColor = Color.parseColor("#000000"),
            surfaceColor = Color.parseColor("#0D0F14"),
            elevatedColor = Color.parseColor("#161A22"),
            strokeColor = Color.parseColor("#242B38"),
            accentColor = Color.parseColor("#38BDF8"),
            accentEndColor = Color.parseColor("#6366F1"),
            secondaryColor = Color.parseColor("#7DD3FC"),
            mutedTextColor = Color.parseColor("#8C96A8")
        )
    )

    fun current(context: Context): OttTheme {
        val savedId = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME, "aurora_jio")
        return themes.firstOrNull { it.id == savedId } ?: themes.first()
    }

    fun setTheme(context: Context, themeId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, themeId)
            .apply()
    }

    @Suppress("DEPRECATION")
    fun applySystemBars(
        activity: Activity,
        theme: OttTheme = current(activity),
        lightStatusIcons: Boolean = theme.isLight
    ) {
        try {
            WindowCompat.setDecorFitsSystemWindows(activity.window, false)
            activity.window.statusBarColor = Color.TRANSPARENT
            activity.window.navigationBarColor = theme.bgColor
            activity.window.decorView.background = screenBackgroundDrawable(theme)
            val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
            controller.isAppearanceLightStatusBars = lightStatusIcons
            controller.isAppearanceLightNavigationBars = theme.isLight
        } catch (_: Exception) {
        }
    }

    fun bottomFadeDrawable(theme: OttTheme): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(
                theme.bgColor,
                ColorUtils.setAlphaComponent(theme.bgColor, 180),
                Color.TRANSPARENT
            )
        )
    }

    fun heroVignetteDrawable(theme: OttTheme = themes.first()): GradientDrawable {
        val midDark = if (theme.isLight) Color.parseColor("#B8090D18") else ColorUtils.setAlphaComponent(theme.bgColor, 185)
        val upperDark = if (theme.isLight) Color.parseColor("#4D090D18") else ColorUtils.setAlphaComponent(theme.bgColor, 55)
        return GradientDrawable(
            GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(
                theme.bgColor,
                midDark,
                upperDark,
                Color.TRANSPARENT
            )
        )
    }

    fun ctaDrawable(theme: OttTheme, radiusDp: Float = 14f, density: Float = 3f): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(theme.accentColor, theme.accentEndColor)
        ).apply {
            cornerRadius = radiusDp * density
        }
    }

    fun pillDrawable(
        fillColor: Int,
        strokeColor: Int = Color.TRANSPARENT,
        radiusDp: Float = 20f,
        density: Float = 3f
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = radiusDp * density
            if (strokeColor != Color.TRANSPARENT) {
                setStroke((1f * density).toInt().coerceAtLeast(1), strokeColor)
            }
        }
    }

    fun screenBackgroundDrawable(theme: OttTheme): Drawable {
        return if (theme.id == "glass_frost") {
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#0D2B5E"),
                    Color.parseColor("#07122B"),
                    Color.parseColor("#1D164B"),
                    Color.parseColor("#0A2444")
                )
            )
        } else {
            ColorDrawable(theme.bgColor)
        }
    }

    fun applyCardStyle(
        card: MaterialCardView?,
        theme: OttTheme,
        density: Float,
        highlighted: Boolean = false
    ) {
        if (card == null) return
        card.setCardBackgroundColor(if (highlighted) theme.elevatedColor else theme.surfaceColor)
        card.strokeColor = if (highlighted) theme.accentColor else theme.strokeColor
        card.strokeWidth = when {
            highlighted -> (1.5f * density).toInt().coerceAtLeast(2)
            theme.id == "glass_frost" -> (1.25f * density).toInt().coerceAtLeast(1)
            else -> (1f * density).toInt().coerceAtLeast(1)
        }
        card.cardElevation = if (theme.isLight) 2f * density else 0f
    }

    fun headerGlassPillDrawable(theme: OttTheme, radiusDp: Float = 20f, density: Float = 3f): GradientDrawable {
        return when {
            theme.id == "glass_frost" -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#7830569C"), Color.parseColor("#5213254D"))
            ).apply {
                cornerRadius = radiusDp * density
                setStroke((1.2f * density).toInt().coerceAtLeast(1), Color.parseColor("#6EFFFFFF"))
            }
            theme.isLight -> pillDrawable(Color.parseColor("#E6FFFFFF"), theme.strokeColor, radiusDp, density)
            else -> pillDrawable(Color.parseColor("#8C12192E"), Color.parseColor("#38FFFFFF"), radiusDp, density)
        }
    }

    fun modalSurfaceColor(theme: OttTheme): Int {
        return if (theme.id == "glass_frost") Color.parseColor("#EB132346") else theme.surfaceColor
    }

    fun glassCardDrawable(theme: OttTheme, radiusDp: Float = 18f, density: Float = 3f): GradientDrawable {
        return if (theme.id == "glass_frost") {
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#66264682"),
                    Color.parseColor("#47122248")
                )
            ).apply {
                cornerRadius = radiusDp * density
                setStroke((1.2f * density).toInt().coerceAtLeast(1), theme.strokeColor)
            }
        } else {
            pillDrawable(theme.surfaceColor, theme.strokeColor, radiusDp, density)
        }
    }

    fun storyRingDrawable(
        theme: OttTheme,
        active: Boolean,
        density: Float = 3f,
        customRingColor: Int? = null
    ): GradientDrawable {
        val c1 = customRingColor ?: theme.accentColor
        val c2 = if (customRingColor != null) theme.secondaryColor else theme.accentEndColor
        val strokeAccent = if (theme.isLight) theme.primaryTextColor else Color.WHITE
        return if (active) {
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(c1, c2, strokeAccent)
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * density
                setStroke((2f * density).toInt().coerceAtLeast(2), strokeAccent)
            }
        } else {
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(c1, c2)
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * density
                alpha = 205
            }
        }
    }

    fun logoResFor(theme: OttTheme): Int = R.drawable.ic_dotwave_badge

    fun bottomNavIconTint(theme: OttTheme): ColorStateList {
        return ColorStateList(
            arrayOf(
                intArrayOf(android.R.attr.state_checked),
                intArrayOf()
            ),
            intArrayOf(
                theme.accentColor,
                theme.mutedTextColor
            )
        )
    }
}
