package com.dotwave.music.music

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import androidx.core.graphics.ColorUtils

data class MusicTheme(
    val id: String,
    val name: String,
    val tagline: String,
    val bgTopColor: Int,
    val bgBottomColor: Int,
    val surfaceColor: Int,
    val elevatedColor: Int,
    val accentColor: Int,
    val accentEndColor: Int,
    val strokeColor: Int,
    val primaryTextColor: Int,
    val mutedTextColor: Int,
    val isLight: Boolean = false,
    val isNothingMono: Boolean = false,
    val isGlass: Boolean = false,
    val modeBadge: String = "DARK",
    val uiArchitecture: String = "apple_music"
)

object MusicThemeManager {

    private const val PREFS_NAME = "nexplay_music_prefs"
    private const val KEY_THEME = "music_theme_id"
    private const val KEY_QUALITY = "music_audio_quality"          // auto | 320 | 160 | 96
    private const val KEY_PLAYER_STYLE = "music_player_style"    // nothing_os | apple_music | spotify_card | echo_vinyl | cinema_stage
    private const val KEY_SEEKBAR_STYLE = "music_seekbar_style"  // m3_wavy | m3_pill | apple_bar | nothing_dots
    private const val KEY_AUTO_LYRICS = "music_auto_lyrics"
    private const val KEY_HAPTICS = "music_haptics_enabled"
    private const val KEY_EQ_PRESET = "music_dsp_eq_preset"        // 0..5
    private const val KEY_BASS_BOOST = "music_dsp_bass_boost"      // 0..1000
    private const val KEY_BOTTOM_STYLE = "music_bottom_nav_style"  // signature | liquid_glass | aurora_pill | dynamic_pill | edge_dock | minimal
    private const val KEY_DYNAMIC_ART = "music_dynamic_artwork"
    private const val KEY_VIDEO_QUALITY = "music_video_quality"      // auto | 1080 | 720 | 480 | 360
    private const val KEY_WIFI_ONLY_DL = "music_wifi_only_dl"
    private const val KEY_RESUME_SESSION = "music_resume_last_session"
    private const val KEY_AUTOPLAY_SIMILAR = "music_autoplay_similar"
    private const val KEY_REDUCED_MOTION = "music_reduced_motion"
    private const val KEY_LIQUID_GLASS = "music_liquid_glass_beta"
    private const val KEY_SHOW_CODEC = "music_show_codec_badge"
    private const val KEY_SWIPE_LYRICS_CHANGE = "music_swipe_lyrics_track"
    private const val KEY_VIDEO_BG = "music_video_bg_enabled"
    private const val KEY_LYRICS_STYLE = "music_lyrics_style"
    private const val KEY_LOUDNESS_BOOST = "music_dsp_loudness_boost" // 0..1000 mB
    private const val KEY_CROSSFADE_SEC = "music_crossfade_sec"     // 0 | 2 | 4 | 6
    private const val KEY_ACTIVE_MUSIC_APP = "music_active_app"       // jiosaavn | youtube | spotify
    private const val KEY_ACCENT_OVERRIDE = "music_accent_override"
    private const val KEY_WAVY_PLAY_PAUSE = "music_wavy_play_pause"
    private const val KEY_THUMB_CORNER_DP = "music_thumb_corner_dp"
    private const val KEY_ROTATING_ART = "music_rotating_art"
    private const val KEY_MINI_BG_STYLE = "music_mini_bg_style"       // follow | dynamic | glass | oled
    private const val KEY_LYRICS_ALIGN = "music_lyrics_align"         // left | center | right
    private const val KEY_HOME_LAYOUT = "music_home_layout"      // nothing_os | apple_music | spotify | jiosaavn | youtube_music | material_you
    private const val KEY_APPEARANCE_MODE = "music_appearance_mode" // dark | light | system
    private const val KEY_MUSIC_LANGUAGE = "music_language_id"   // all | hindi | english | punjabi | tamil | telugu | marathi | bengali | bhojpuri
    private const val KEY_MUSIC_LANGUAGES = "music_languages_set"
    private const val KEY_LANGUAGE_CHOSEN = "music_language_chosen"
    private const val KEY_CUSTOM_THEME_ON = "music_custom_theme_on"
    private const val KEY_CUSTOM_BG = "music_custom_bg"
    private const val KEY_CUSTOM_ACCENT = "music_custom_accent"
    private const val KEY_CUSTOM_LIGHT = "music_custom_light"
    private const val KEY_SHOW_HERO = "music_home_show_hero"
    private const val KEY_SHOW_QUICK_DIAL = "music_home_show_quick_dial"
    private const val KEY_SHOW_RECENT = "music_home_show_recent"
    private const val KEY_STEREO_WIDTH = "music_dsp_stereo_width"
    private const val KEY_PLAYBACK_PITCH = "music_dsp_pitch"
    private const val KEY_SPONSOR_BLOCK = "music_sponsor_block"

    val accentColorSwatches = listOf(
        0 to "Nothing Red",
        Color.parseColor("#D71921") to "Red",
        Color.parseColor("#FFFFFF") to "Pure White",
        Color.parseColor("#1ED760") to "Spotify",
        Color.parseColor("#3B82F6") to "Cobalt",
        Color.parseColor("#A855F7") to "Violet",
        Color.parseColor("#F59E0B") to "Gold",
        Color.parseColor("#C8F526") to "Lime"
    )

    val musicBottomStyles = listOf(
        "minimal" to "Nothing Dots",
        "signature" to "Glow Dock",
        "liquid_glass" to "Liquid Glass",
        "aurora_pill" to "Aurora Wave",
        "dynamic_pill" to "Compact Pill",
        "edge_dock" to "Studio Edge",
        "neo_split" to "Neo Accent Dock",
        "monolith_bar" to "Monolith Full Bar"
    )

    val lyricsStyles = listOf(
        "typewriter_mono" to "Nothing Mono",
        "apple_float" to "Apple Float",
        "spotify_bold" to "Spotify Bold",
        "karaoke_glow" to "Karaoke Pill",
        "cinema_sub" to "Cinema Sub"
    )

    val nowPlayingStyles = listOf(
        "nothing_dots" to "Nothing Dot Console",
        "material_you" to "Material You",
        "vinyl_studio" to "Studio Turntable",
        "ember_glass" to "Ember Frosted",
        "violet_halo" to "Violet Halo",
        "lime_volt" to "Lime Studio"
    )

    val themes: List<MusicTheme> = listOf(
        MusicTheme(
            id = "nothing_dots",
            name = "Nothing Dark",
            tagline = "AMOLED Black • White & Red Dot-Matrix OS",
            bgTopColor = Color.parseColor("#000000"),
            bgBottomColor = Color.parseColor("#050506"),
            surfaceColor = Color.parseColor("#0E0E11"),
            elevatedColor = Color.parseColor("#18181D"),
            accentColor = Color.parseColor("#D71921"),
            accentEndColor = Color.parseColor("#FF2E37"),
            strokeColor = Color.parseColor("#27272E"),
            primaryTextColor = Color.parseColor("#FFFFFF"),
            mutedTextColor = Color.parseColor("#8E8E98"),
            isNothingMono = true,
            modeBadge = "DARK DOTS",
            uiArchitecture = "nothing_dots"
        ),
        MusicTheme(
            id = "nothing_light",
            name = "Nothing Light",
            tagline = "Paper White • Ink Black & Red Dot-Matrix OS",
            bgTopColor = Color.parseColor("#F5F5F7"),
            bgBottomColor = Color.parseColor("#ECECF0"),
            surfaceColor = Color.parseColor("#FFFFFF"),
            elevatedColor = Color.parseColor("#E6E6EC"),
            accentColor = Color.parseColor("#D71921"),
            accentEndColor = Color.parseColor("#B9151C"),
            strokeColor = Color.parseColor("#D4D4DE"),
            primaryTextColor = Color.parseColor("#0A0A0C"),
            mutedTextColor = Color.parseColor("#5C5C66"),
            isLight = true,
            isNothingMono = true,
            modeBadge = "LIGHT DOTS",
            uiArchitecture = "nothing_dots"
        ),
        MusicTheme(
            id = "material_you_dark",
            name = "Material You Dark",
            tagline = "Material 3 • Dynamic Tonal Slate & Periwinkle",
            bgTopColor = Color.parseColor("#111318"),
            bgBottomColor = Color.parseColor("#181C24"),
            surfaceColor = Color.parseColor("#1D222B"),
            elevatedColor = Color.parseColor("#282E3B"),
            accentColor = Color.parseColor("#8AB4F8"),
            accentEndColor = Color.parseColor("#6366F1"),
            strokeColor = Color.parseColor("#343C4D"),
            primaryTextColor = Color.parseColor("#E3E2E6"),
            mutedTextColor = Color.parseColor("#9AA0AD"),
            modeBadge = "M3 DARK",
            uiArchitecture = "material_you"
        ),
        MusicTheme(
            id = "material_you_light",
            name = "Material You Light",
            tagline = "Material 3 • Crisp Tonal Ivory & Cobalt",
            bgTopColor = Color.parseColor("#F7F9FF"),
            bgBottomColor = Color.parseColor("#EEF2FC"),
            surfaceColor = Color.parseColor("#FFFFFF"),
            elevatedColor = Color.parseColor("#E4EAF8"),
            accentColor = Color.parseColor("#3B5BDB"),
            accentEndColor = Color.parseColor("#5C7CFA"),
            strokeColor = Color.parseColor("#CFD8EC"),
            primaryTextColor = Color.parseColor("#1A1C22"),
            mutedTextColor = Color.parseColor("#596070"),
            isLight = true,
            modeBadge = "M3 LIGHT",
            uiArchitecture = "material_you"
        ),
        MusicTheme(
            id = "vinyl_studio",
            name = "Studio Turntable",
            tagline = "Paper White • Spinning Vinyl Record & Clean Ink",
            bgTopColor = Color.parseColor("#F5F6FA"),
            bgBottomColor = Color.parseColor("#EAEDF6"),
            surfaceColor = Color.parseColor("#FFFFFF"),
            elevatedColor = Color.parseColor("#EDEFF7"),
            accentColor = Color.parseColor("#111318"),
            accentEndColor = Color.parseColor("#2B2F3A"),
            strokeColor = Color.parseColor("#DCE1EC"),
            primaryTextColor = Color.parseColor("#111318"),
            mutedTextColor = Color.parseColor("#5B6275"),
            isLight = true,
            modeBadge = "LIGHT",
            uiArchitecture = "vinyl_studio"
        ),
        MusicTheme(
            id = "ember_glass",
            name = "Ember Frosted",
            tagline = "Twilight Plum • Violet-to-Sunset Frosted Glass",
            bgTopColor = Color.parseColor("#170F21"),
            bgBottomColor = Color.parseColor("#0B0810"),
            surfaceColor = Color.parseColor("#1E1529"),
            elevatedColor = Color.parseColor("#2A1E38"),
            accentColor = Color.parseColor("#F97316"),
            accentEndColor = Color.parseColor("#8B5CF6"),
            strokeColor = Color.parseColor("#3E2E54"),
            primaryTextColor = Color.parseColor("#FFFFFF"),
            mutedTextColor = Color.parseColor("#B6A8C9"),
            isGlass = true,
            modeBadge = "EMBER",
            uiArchitecture = "ember_glass"
        ),
        MusicTheme(
            id = "violet_halo",
            name = "Violet Halo",
            tagline = "Midnight Plum • Circular Amethyst Ring Stage",
            bgTopColor = Color.parseColor("#100A19"),
            bgBottomColor = Color.parseColor("#170E29"),
            surfaceColor = Color.parseColor("#1A122B"),
            elevatedColor = Color.parseColor("#261A3E"),
            accentColor = Color.parseColor("#A855F7"),
            accentEndColor = Color.parseColor("#7C3AED"),
            strokeColor = Color.parseColor("#38265E"),
            primaryTextColor = Color.parseColor("#F8FAFC"),
            mutedTextColor = Color.parseColor("#A898C7"),
            isGlass = true,
            modeBadge = "HALO",
            uiArchitecture = "violet_halo"
        ),
        MusicTheme(
            id = "lime_volt",
            name = "Lime Studio",
            tagline = "Graphite Noir • Electric Lime High Contrast",
            bgTopColor = Color.parseColor("#0A0C0B"),
            bgBottomColor = Color.parseColor("#111612"),
            surfaceColor = Color.parseColor("#151917"),
            elevatedColor = Color.parseColor("#202622"),
            accentColor = Color.parseColor("#C8F526"),
            accentEndColor = Color.parseColor("#9EE818"),
            strokeColor = Color.parseColor("#2D362B"),
            primaryTextColor = Color.parseColor("#F9FAFB"),
            mutedTextColor = Color.parseColor("#9CA3AF"),
            modeBadge = "LIME",
            uiArchitecture = "lime_volt"
        )
    )

    val appLayouts = listOf(
        Triple("nothing_os", "Nothing OS", "Dot-Matrix Console • Black, White & Red"),
        Triple("apple_music", "Apple Music", "Editorial Spotlight • Crimson & Frosted"),
        Triple("spotify", "Spotify", "Quick Dial Mixes • Emerald Pulse"),
        Triple("jiosaavn", "JioSaavn", "Bollywood & Charts • Teal Studio"),
        Triple("youtube_music", "YouTube Music", "Quick Picks & Reels • High Contrast"),
        Triple("material_you", "Material You", "Material 3 Tonal • Adaptive Cobalt")
    )

    val musicLanguages = listOf(
        Triple("all", "All Languages (Global + India)", "Hindi, English, Punjabi & Trending"),
        Triple("hindi", "Hindi", "Bollywood, Indie & Romantic Hits"),
        Triple("english", "English", "Global Pop, Hip-Hop & Chill"),
        Triple("punjabi", "Punjabi", "Bhangra, Hip-Hop & Urban Beats"),
        Triple("tamil", "Tamil", "Kollywood, Anirudh & Melody"),
        Triple("telugu", "Telugu", "Tollywood, Mass Beats & OST"),
        Triple("marathi", "Marathi", "Marathi Pop, Lavani & Classics"),
        Triple("bengali", "Bengali", "Tollywood, Rabindra & Indie"),
        Triple("bhojpuri", "Bhojpuri", "Trending Bhojpuri & Folk Hits"),
        Triple("haryanvi", "Haryanvi", "Desi Beats & Trending Hits")
    )

    fun getAppearanceMode(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_APPEARANCE_MODE, "dark") ?: "dark"

    fun setAppearanceMode(ctx: Context, mode: String) {
        val clean = when (mode) {
            "light", "system" -> mode
            else -> "dark"
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_APPEARANCE_MODE, clean).apply()
    }

    fun getHomeLayout(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_HOME_LAYOUT, "nothing_os") ?: "nothing_os"

    fun setHomeLayout(ctx: Context, layoutId: String) {
        val clean = if (appLayouts.any { it.first == layoutId }) layoutId else "nothing_os"
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_HOME_LAYOUT, clean).apply()
    }

    fun getMusicLanguages(ctx: Context): Set<String> {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_MUSIC_LANGUAGES, null)
        if (!set.isNullOrEmpty()) return set
        val single = prefs.getString(KEY_MUSIC_LANGUAGE, "all") ?: "all"
        return setOf(single)
    }

    fun setMusicLanguages(ctx: Context, langs: Set<String>) {
        val clean = if (langs.isEmpty() || langs.contains("all")) setOf("all") else langs
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_MUSIC_LANGUAGES, clean)
            .putString(KEY_MUSIC_LANGUAGE, clean.firstOrNull() ?: "all")
            .putBoolean(KEY_LANGUAGE_CHOSEN, true)
            .apply()
    }

    fun getMusicLanguage(ctx: Context): String =
        getMusicLanguages(ctx).firstOrNull() ?: "all"

    fun setMusicLanguage(ctx: Context, langId: String) {
        setMusicLanguages(ctx, setOf(langId))
    }

    fun hasChosenLanguage(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_LANGUAGE_CHOSEN, false)

    fun isCustomThemeEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_CUSTOM_THEME_ON, false)

    fun setCustomTheme(ctx: Context, bgColor: Int, accentColor: Int, isLight: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CUSTOM_THEME_ON, true)
            .putInt(KEY_CUSTOM_BG, bgColor)
            .putInt(KEY_CUSTOM_ACCENT, accentColor)
            .putBoolean(KEY_CUSTOM_LIGHT, isLight)
            .putString(KEY_APPEARANCE_MODE, if (isLight) "light" else "dark")
            .apply()
    }

    fun clearCustomTheme(ctx: Context) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_CUSTOM_THEME_ON, false).apply()
    }

    fun current(ctx: Context): MusicTheme {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_CUSTOM_THEME_ON, false)) {
            val bg = prefs.getInt(KEY_CUSTOM_BG, Color.BLACK)
            val acc = prefs.getInt(KEY_CUSTOM_ACCENT, Color.parseColor("#D71921"))
            val isLight = prefs.getBoolean(KEY_CUSTOM_LIGHT, false)
            val surface = ColorUtils.blendARGB(bg, if (isLight) Color.WHITE else Color.WHITE, if (isLight) 0.65f else 0.06f)
            val elevated = ColorUtils.blendARGB(bg, if (isLight) Color.BLACK else Color.WHITE, if (isLight) 0.06f else 0.12f)
            val stroke = ColorUtils.blendARGB(bg, if (isLight) Color.BLACK else Color.WHITE, 0.18f)
            return MusicTheme(
                id = "custom_user",
                name = "Custom Theme",
                tagline = "User Created Studio Theme",
                bgTopColor = bg,
                bgBottomColor = ColorUtils.blendARGB(bg, acc, 0.06f),
                surfaceColor = surface,
                elevatedColor = elevated,
                accentColor = acc,
                accentEndColor = ColorUtils.blendARGB(acc, Color.BLACK, 0.2f),
                strokeColor = stroke,
                primaryTextColor = if (isLight) Color.parseColor("#0A0A0C") else Color.WHITE,
                mutedTextColor = if (isLight) Color.parseColor("#5C5C66") else Color.parseColor("#9A9AA6"),
                isLight = isLight,
                isNothingMono = getHomeLayout(ctx) == "nothing_os",
                modeBadge = "CUSTOM",
                uiArchitecture = if (getHomeLayout(ctx) == "nothing_os") "nothing_dots" else getHomeLayout(ctx)
            )
        }
        val appearance = getAppearanceMode(ctx)
        val isLight = when (appearance) {
            "light" -> true
            "system" -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES
            else -> false
        }
        val layout = getHomeLayout(ctx)
        val base = buildThemeFor(layout, isLight)
        val override = getAccentColorOverride(ctx)
        return if (override != 0 && !base.isNothingMono) {
            base.copy(
                accentColor = override,
                accentEndColor = ColorUtils.blendARGB(override, Color.BLACK, 0.22f)
            )
        } else {
            base
        }
    }

    private fun buildThemeFor(layout: String, isLight: Boolean): MusicTheme {
        val (accent, accentEnd, label) = when (layout) {
            "apple_music" -> Triple(Color.parseColor("#FA243C"), Color.parseColor("#D61830"), "APPLE")
            "spotify" -> Triple(Color.parseColor("#1ED760"), Color.parseColor("#169C46"), "SPOTIFY")
            "jiosaavn" -> Triple(Color.parseColor("#2BC5B4"), Color.parseColor("#199E8F"), "SAAVN")
            "youtube_music" -> Triple(Color.parseColor("#FF0033"), Color.parseColor("#C90028"), "YOUTUBE")
            "material_you" -> if (isLight) {
                Triple(Color.parseColor("#3B5BDB"), Color.parseColor("#5C7CFA"), "M3 LIGHT")
            } else {
                Triple(Color.parseColor("#8AB4F8"), Color.parseColor("#6366F1"), "M3 DARK")
            }
            else -> Triple(Color.parseColor("#D71921"), Color.parseColor("#FF2E37"), if (isLight) "LIGHT DOTS" else "DARK DOTS")
        }
        val isNothing = layout == "nothing_os"
        val isGlass = layout == "apple_music" && !isLight
        return if (isLight) {
            MusicTheme(
                id = "${layout}_light",
                name = appLayouts.firstOrNull { it.first == layout }?.second ?: "DotWave",
                tagline = if (isNothing) "Paper White • Ink Black & Red Dot-Matrix" else "Crisp Light • High Contrast",
                bgTopColor = if (layout == "material_you") Color.parseColor("#F7F9FF") else Color.parseColor("#F5F5F7"),
                bgBottomColor = if (layout == "material_you") Color.parseColor("#EEF2FC") else Color.parseColor("#ECECF0"),
                surfaceColor = Color.parseColor("#FFFFFF"),
                elevatedColor = if (layout == "material_you") Color.parseColor("#E4EAF8") else Color.parseColor("#EAEAEF"),
                accentColor = accent,
                accentEndColor = accentEnd,
                strokeColor = if (layout == "material_you") Color.parseColor("#CFD8EC") else Color.parseColor("#D4D4DE"),
                primaryTextColor = Color.parseColor("#0A0A0C"),
                mutedTextColor = Color.parseColor("#5C5C66"),
                isLight = true,
                isNothingMono = isNothing,
                isGlass = isGlass,
                modeBadge = label,
                uiArchitecture = if (isNothing) "nothing_dots" else layout
            )
        } else {
            MusicTheme(
                id = "${layout}_dark",
                name = appLayouts.firstOrNull { it.first == layout }?.second ?: "DotWave",
                tagline = if (isNothing) "AMOLED Black • White & Red Dot-Matrix" else "Deep Dark • High Contrast",
                bgTopColor = when (layout) {
                    "material_you" -> Color.parseColor("#111318")
                    "spotify" -> Color.parseColor("#0B0D0C")
                    "jiosaavn" -> Color.parseColor("#071012")
                    else -> Color.parseColor("#000000")
                },
                bgBottomColor = when (layout) {
                    "material_you" -> Color.parseColor("#181C24")
                    "spotify" -> Color.parseColor("#121614")
                    "jiosaavn" -> Color.parseColor("#0C191B")
                    else -> Color.parseColor("#050506")
                },
                surfaceColor = when (layout) {
                    "material_you" -> Color.parseColor("#1D222B")
                    "spotify" -> Color.parseColor("#141816")
                    else -> Color.parseColor("#0E0E11")
                },
                elevatedColor = when (layout) {
                    "material_you" -> Color.parseColor("#282E3B")
                    "spotify" -> Color.parseColor("#1F2522")
                    else -> Color.parseColor("#18181D")
                },
                accentColor = accent,
                accentEndColor = accentEnd,
                strokeColor = if (layout == "material_you") Color.parseColor("#343C4D") else Color.parseColor("#27272E"),
                primaryTextColor = Color.parseColor("#FFFFFF"),
                mutedTextColor = Color.parseColor("#8E8E98"),
                isLight = false,
                isNothingMono = isNothing,
                isGlass = isGlass,
                modeBadge = label,
                uiArchitecture = if (isNothing) "nothing_dots" else layout
            )
        }
    }

    fun toggleNothingDarkLight(ctx: Context): MusicTheme {
        val cur = current(ctx)
        setAppearanceMode(ctx, if (cur.isLight) "dark" else "light")
        return current(ctx)
    }

    fun getAccentColorOverride(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_ACCENT_OVERRIDE, 0)

    fun setAccentColorOverride(ctx: Context, color: Int) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_ACCENT_OVERRIDE, color).apply()
    }

    fun isWavyPlayPause(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_WAVY_PLAY_PAUSE, true)

    fun setWavyPlayPause(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_WAVY_PLAY_PAUSE, enabled).apply()
    }

    fun getThumbCornerDp(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_THUMB_CORNER_DP, 24)

    fun setThumbCornerDp(ctx: Context, dpVal: Int) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_THUMB_CORNER_DP, dpVal.coerceIn(4, 34)).apply()
    }

    fun isRotatingArt(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ROTATING_ART, true)

    fun setRotatingArt(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ROTATING_ART, enabled).apply()
    }

    fun getMiniBgStyle(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_MINI_BG_STYLE, "follow") ?: "follow"

    fun setMiniBgStyle(ctx: Context, style: String) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MINI_BG_STYLE, style).apply()
    }

    fun getLyricsAlign(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_LYRICS_ALIGN, "left") ?: "left"

    fun setLyricsAlign(ctx: Context, align: String) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LYRICS_ALIGN, align).apply()
    }

    fun isShowHeroCarousel(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_HERO, true)

    fun setShowHeroCarousel(ctx: Context, show: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_HERO, show).apply()
    }

    fun isShowQuickDial(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_QUICK_DIAL, true)

    fun setShowQuickDial(ctx: Context, show: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_QUICK_DIAL, show).apply()
    }

    fun isShowRecentStrip(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_RECENT, true)

    fun setShowRecentStrip(ctx: Context, show: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_RECENT, show).apply()
    }

    fun rawThemeId(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_THEME, "nothing_dots") ?: "nothing_dots"

    fun isDynamicArtworkColors(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_DYNAMIC_ART, true)

    fun setDynamicArtworkColors(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_DYNAMIC_ART, enabled).apply()
    }

    fun getPreferredVideoQuality(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_VIDEO_QUALITY, "auto") ?: "auto"

    fun setPreferredVideoQuality(ctx: Context, quality: String) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_VIDEO_QUALITY, quality).apply()
    }

    fun isWifiOnlyDownloads(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_WIFI_ONLY_DL, false)

    fun setWifiOnlyDownloads(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_WIFI_ONLY_DL, enabled).apply()
    }

    fun isResumeLastSession(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_RESUME_SESSION, true)

    fun setResumeLastSession(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_RESUME_SESSION, enabled).apply()
    }

    fun isAutoplaySimilar(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_AUTOPLAY_SIMILAR, true)

    fun setAutoplaySimilar(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTOPLAY_SIMILAR, enabled).apply()
    }

    fun isReducedMotion(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_REDUCED_MOTION, false)

    fun setReducedMotion(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_REDUCED_MOTION, enabled).apply()
    }

    fun isLiquidGlassEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_LIQUID_GLASS, true)

    fun setLiquidGlassEnabled(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_LIQUID_GLASS, enabled).apply()
    }

    fun isShowCodecBadge(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_CODEC, true)

    fun setShowCodecBadge(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHOW_CODEC, enabled).apply()
    }

    fun isSwipeToChangeSong(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SWIPE_LYRICS_CHANGE, true)

    fun setSwipeToChangeSong(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_SWIPE_LYRICS_CHANGE, enabled).apply()
    }

    fun isVideoBgEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_VIDEO_BG, true)

    fun setVideoBgEnabled(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_VIDEO_BG, enabled).apply()
    }

    fun setTheme(ctx: Context, themeId: String) {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val matched = themes.firstOrNull { it.id == themeId }
        val edit = prefs.edit().putString(KEY_THEME, themeId)
        // Automatically switch the full UI/UX architecture to match the chosen concept
        val arch = when {
            themeId == "follow_system" -> "nothing_dots"
            matched != null -> matched.uiArchitecture
            else -> null
        }
        if (arch != null) {
            edit.putString(KEY_PLAYER_STYLE, arch)
            val bottom = when (arch) {
                "vinyl_studio" -> "edge_dock"
                "ember_glass" -> "liquid_glass"
                "violet_halo" -> "aurora_pill"
                "lime_volt" -> "signature"
                "nothing_dots" -> "minimal"
                else -> "minimal"
            }
            edit.putString(KEY_BOTTOM_STYLE, bottom)
        }
        edit.apply()
    }

    fun getAudioQuality(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_QUALITY, "auto") ?: "auto"

    fun setAudioQuality(ctx: Context, quality: String) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_QUALITY, quality).apply()
    }

    fun getPlayerStyle(ctx: Context): String {
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PLAYER_STYLE, "nothing_dots") ?: "nothing_dots"
        return when (raw) {
            "vinyl_pop", "echo_vinyl", "cassette_retro" -> "vinyl_studio"
            "apple_music", "cinema_stage", "jiohotstar", "netflix_noir", "amazon_music",
            "youtube_music", "magazine_editorial", "spatial_3d", "minimal_simple",
            "spectrum_aura", "material_mist" -> "ember_glass"
            "spotify", "spotify_card", "jiosaavn", "aurora_disc" -> "violet_halo"
            "volt_neon" -> "lime_volt"
            "nothing_mono", "nothing_os" -> "nothing_dots"
            else -> if (nowPlayingStyles.any { it.first == raw }) raw else "nothing_dots"
        }
    }

    fun setPlayerStyle(ctx: Context, style: String) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PLAYER_STYLE, style).apply()
    }

    fun getSeekBarStyle(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SEEKBAR_STYLE, "nothing_dots") ?: "nothing_dots"

    fun setSeekBarStyle(ctx: Context, style: String) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SEEKBAR_STYLE, style).apply()
    }

    fun getLyricsStyle(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_LYRICS_STYLE, "typewriter_mono") ?: "typewriter_mono"

    fun setLyricsStyle(ctx: Context, style: String) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LYRICS_STYLE, style).apply()
    }

    fun getAutoLyrics(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_LYRICS, true)

    fun setAutoLyrics(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_LYRICS, enabled).apply()
    }

    fun getHapticsEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_HAPTICS, true)

    fun setHapticsEnabled(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HAPTICS, enabled).apply()
    }

    fun getEqPreset(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_EQ_PRESET, 0)

    fun setEqPreset(ctx: Context, preset: Int) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_EQ_PRESET, preset).apply()
    }

    fun getBassBoost(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_BASS_BOOST, 220)

    fun setBassBoost(ctx: Context, strength: Int) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_BASS_BOOST, strength.coerceIn(0, 1000)).apply()
    }

    fun getLoudnessBoost(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_LOUDNESS_BOOST, 180)

    fun setLoudnessBoost(ctx: Context, millibels: Int) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_LOUDNESS_BOOST, millibels.coerceIn(0, 1000)).apply()
    }

    fun getCrossfadeSec(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_CROSSFADE_SEC, 2)

    fun setCrossfadeSec(ctx: Context, sec: Int) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_CROSSFADE_SEC, sec.coerceIn(0, 8)).apply()
    }

    fun getStereoWidth(ctx: Context): Float =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getFloat(KEY_STEREO_WIDTH, 1.0f).coerceIn(1.0f, 2.0f)

    fun setStereoWidth(ctx: Context, width: Float) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_STEREO_WIDTH, width.coerceIn(1.0f, 2.0f)).apply()
    }

    fun getPlaybackPitch(ctx: Context): Float =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getFloat(KEY_PLAYBACK_PITCH, 1.0f).coerceIn(0.6f, 1.5f)

    fun setPlaybackPitch(ctx: Context, pitch: Float) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_PLAYBACK_PITCH, pitch.coerceIn(0.6f, 1.5f)).apply()
    }

    fun isSponsorBlockEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SPONSOR_BLOCK, true)

    fun setSponsorBlockEnabled(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SPONSOR_BLOCK, enabled).apply()
    }

    fun getActiveMusicApp(ctx: Context): String {
        val v = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_MUSIC_APP, "jiosaavn") ?: "jiosaavn"
        return when (v) {
            "youtube" -> "youtube"
            "spotify" -> "spotify"
            else -> "jiosaavn"
        }
    }

    fun setActiveMusicApp(ctx: Context, appId: String) {
        val clean = when (appId) {
            "youtube" -> "youtube"
            "spotify" -> "spotify"
            else -> "jiosaavn"
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACTIVE_MUSIC_APP, clean).apply()
    }

    fun getMusicBottomStyle(ctx: Context): String =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_BOTTOM_STYLE, "minimal") ?: "minimal"

    fun setMusicBottomStyle(ctx: Context, style: String) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_BOTTOM_STYLE, style).apply()
    }

    fun screenBackgroundDrawable(theme: MusicTheme): Drawable {
        if (theme.isNothingMono) {
            return GradientDrawable().apply { setColor(theme.bgTopColor) }
        }
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(theme.bgTopColor, theme.bgBottomColor)
        )
    }

    fun cardDrawable(theme: MusicTheme, radiusDp: Float, density: Float, highlighted: Boolean = false): GradientDrawable {
        if (theme.isGlass) {
            val top = if (theme.isLight) {
                Color.parseColor("#E6FFFFFF")
            } else {
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(theme.elevatedColor, Color.WHITE, 0.14f), 178)
            }
            val bottom = if (theme.isLight) {
                Color.parseColor("#BDF3F6FC")
            } else {
                ColorUtils.setAlphaComponent(theme.surfaceColor, 154)
            }
            val rim = if (highlighted) {
                theme.accentColor
            } else if (theme.isLight) {
                Color.parseColor("#EEFFFFFF")
            } else {
                Color.parseColor("#62FFFFFF")
            }
            return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
                cornerRadius = radiusDp * density
                setStroke(((if (highlighted) 1.6f else 1.2f) * density).toInt().coerceAtLeast(1), rim)
            }
        }

        val fill = if (theme.isNothingMono) {
            theme.surfaceColor
        } else if (theme.isLight) {
            ColorUtils.setAlphaComponent(theme.surfaceColor, 245)
        } else {
            ColorUtils.setAlphaComponent(theme.surfaceColor, 232)
        }
        val stroke = if (highlighted) theme.accentColor else theme.strokeColor
        val strokeW = (if (highlighted) 1.5f else 1f) * density
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radiusDp * density
            setStroke(strokeW.toInt().coerceAtLeast(1), stroke)
        }
    }

    fun pillDrawable(fill: Int, stroke: Int, radiusDp: Float, density: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radiusDp * density
            if (stroke != Color.TRANSPARENT) {
                setStroke((1f * density).toInt().coerceAtLeast(1), stroke)
            }
        }
    }

    fun ctaDrawable(theme: MusicTheme, radiusDp: Float, density: Float): GradientDrawable {
        return if (theme.isNothingMono) {
            GradientDrawable().apply {
                setColor(theme.accentColor)
                cornerRadius = radiusDp * density
            }
        } else {
            GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(theme.accentColor, theme.accentEndColor)
            ).apply {
                cornerRadius = radiusDp * density
            }
        }
    }

    fun dotCardDrawable(theme: MusicTheme, radiusDp: Float, density: Float, highlighted: Boolean = false): Drawable {
        val stroke = if (highlighted) theme.accentColor else theme.strokeColor
        val dotCol = if (theme.isLight) Color.parseColor("#0A0A0C") else Color.WHITE
        return DotGridCardDrawable(theme.surfaceColor, stroke, dotCol, radiusDp, density)
    }

    fun modalColor(theme: MusicTheme): Int = theme.surfaceColor

    fun ctaTextColor(theme: MusicTheme): Int {
        val luminance = ColorUtils.calculateLuminance(theme.accentColor)
        return if (theme.uiArchitecture == "lime_volt" || luminance > 0.50) Color.BLACK else Color.WHITE
    }
}
