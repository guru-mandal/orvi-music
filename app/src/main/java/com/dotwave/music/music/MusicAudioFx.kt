package com.dotwave.music.music

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * Real-time Android AudioFx DSP (5-Band Equalizer + BassBoost) bound to ExoPlayer's audioSessionId.
 */
object MusicAudioFx {

    data class EqPreset(val id: Int, val name: String, val desc: String, val bandMillibels: IntArray, val defaultBass: Int)

    val presets = listOf(
        EqPreset(0, "Studio Flat", "Pure uncolored signal", intArrayOf(0, 0, 0, 0, 0), 120),
        EqPreset(1, "Deep Bass", "Sub-bass punch & warmth", intArrayOf(420, 260, 40, -20, 120), 680),
        EqPreset(2, "Spatial HD", "Wide stage & crisp sparkle", intArrayOf(280, 110, -80, 220, 390), 420),
        EqPreset(3, "Vocal Clear", "Forward studio voice", intArrayOf(-120, -40, 280, 340, 180), 140),
        EqPreset(4, "EDM Club", "Heavy kick & bright highs", intArrayOf(460, 300, -100, 180, 360), 760),
        EqPreset(5, "Late Night", "Balanced gentle contour", intArrayOf(180, 90, 60, 110, 80), 260)
    )

    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    fun attach(context: Context, audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (attachedSessionId != audioSessionId) {
            release()
            attachedSessionId = audioSessionId
            runCatching {
                equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            }
            runCatching {
                bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
            }
            runCatching {
                loudnessEnhancer = LoudnessEnhancer(audioSessionId)
            }
        }
        applySaved(context)
    }

    fun applySaved(context: Context) {
        val presetId = MusicThemeManager.getEqPreset(context)
        val bass = MusicThemeManager.getBassBoost(context)
        val loudness = MusicThemeManager.getLoudnessBoost(context)
        val spec = presets.firstOrNull { it.id == presetId } ?: presets.first()

        runCatching {
            val eq = equalizer ?: return@runCatching
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minLv = range[0].toInt()
            val maxLv = range[1].toInt()
            for (b in 0 until bands) {
                val target = spec.bandMillibels.getOrElse(b) { spec.bandMillibels.last() }
                eq.setBandLevel(b.toShort(), target.coerceIn(minLv, maxLv).toShort())
            }
            eq.enabled = presetId != 0
        }
        runCatching {
            val bb = bassBoost ?: return@runCatching
            if (bb.strengthSupported) {
                bb.setStrength(bass.coerceIn(0, 1000).toShort())
                bb.enabled = bass > 20
            }
        }
        runCatching {
            val le = loudnessEnhancer ?: return@runCatching
            le.setTargetGain(loudness.coerceIn(0, 1000))
            le.enabled = loudness > 20
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        attachedSessionId = 0
    }

    fun showSheet(context: Context) {
        val theme = MusicThemeManager.current(context)
        val dp = context.resources.displayMetrics.density
        val dialog = BottomSheetDialog(context)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val r = 24f * dp
            background = GradientDrawable().apply {
                setColor(MusicThemeManager.modalColor(theme))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setStroke((1.2f * dp).toInt().coerceAtLeast(1), theme.strokeColor)
            }
            setPadding((20 * dp).toInt(), (18 * dp).toInt(), (20 * dp).toInt(), (26 * dp).toInt())
        }

        root.addView(TextView(context).apply {
            text = "Audio Lab • Equalizer & Bass"
            setTextColor(theme.primaryTextColor)
            textSize = 17.5f
            setTypeface(null, Typeface.BOLD)
        })
        root.addView(TextView(context).apply {
            text = "Live 5-band DSP tuning + hardware Bass Boost"
            setTextColor(theme.mutedTextColor)
            textSize = 12f
            setPadding(0, (2 * dp).toInt(), 0, (14 * dp).toInt())
        })

        val bassHeader = TextView(context).apply {
            val pct = (MusicThemeManager.getBassBoost(context) / 10).coerceIn(0, 100)
            text = "Sub-Bass Boost: $pct%"
            setTextColor(theme.accentColor)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        }
        root.addView(bassHeader)

        val bassSeek = SeekBar(context).apply {
            max = 1000
            progress = MusicThemeManager.getBassBoost(context)
            progressTintList = android.content.res.ColorStateList.valueOf(theme.accentColor)
            thumbTintList = android.content.res.ColorStateList.valueOf(theme.accentColor)
            setPadding(0, (6 * dp).toInt(), 0, (14 * dp).toInt())
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    bassHeader.text = "Sub-Bass Boost: ${(p / 10).coerceIn(0, 100)}%"
                    if (fromUser) {
                        MusicThemeManager.setBassBoost(context, p)
                        applySaved(context)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) { MusicHaptics.tick(sb) }
                override fun onStopTrackingTouch(sb: SeekBar?) { MusicHaptics.confirm(sb) }
            })
        }
        root.addView(bassSeek)

        val loudHeader = TextView(context).apply {
            val pct = (MusicThemeManager.getLoudnessBoost(context) / 10).coerceIn(0, 100)
            text = "Loudness & Vocal Clarity Boost: $pct%"
            setTextColor(theme.accentEndColor)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        }
        root.addView(loudHeader)

        val loudSeek = SeekBar(context).apply {
            max = 1000
            progress = MusicThemeManager.getLoudnessBoost(context)
            progressTintList = android.content.res.ColorStateList.valueOf(theme.accentEndColor)
            thumbTintList = android.content.res.ColorStateList.valueOf(theme.accentEndColor)
            setPadding(0, (6 * dp).toInt(), 0, (14 * dp).toInt())
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    loudHeader.text = "Loudness & Vocal Clarity Boost: ${(p / 10).coerceIn(0, 100)}%"
                    if (fromUser) {
                        MusicThemeManager.setLoudnessBoost(context, p)
                        applySaved(context)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) { MusicHaptics.tick(sb) }
                override fun onStopTrackingTouch(sb: SeekBar?) { MusicHaptics.confirm(sb) }
            })
        }
        root.addView(loudSeek)

        // Echo-Music Audio DSP 8D Spatial Stereo Width Slider
        val curWidth = MusicThemeManager.getStereoWidth(context)
        val stereoHeader = TextView(context).apply {
            val pct = (((curWidth - 1.0f) * 100f).toInt()).coerceIn(0, 100)
            text = "8D Spatial Stereo Stage: $pct%"
            setTextColor(theme.accentColor)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        }
        root.addView(stereoHeader)

        val stereoSeek = SeekBar(context).apply {
            max = 100
            progress = (((curWidth - 1.0f) * 100f).toInt()).coerceIn(0, 100)
            progressTintList = android.content.res.ColorStateList.valueOf(theme.accentColor)
            thumbTintList = android.content.res.ColorStateList.valueOf(theme.accentColor)
            setPadding(0, (6 * dp).toInt(), 0, (14 * dp).toInt())
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    stereoHeader.text = "8D Spatial Stereo Stage: $p%"
                    if (fromUser) {
                        MusicPlayerController.setStereoWidth(context, 1.0f + (p / 100f))
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) { MusicHaptics.tick(sb) }
                override fun onStopTrackingTouch(sb: SeekBar?) { MusicHaptics.confirm(sb) }
            })
        }
        root.addView(stereoSeek)

        // Echo Vibe & Tempo Presets (Normal / Slowed + Chill / Nightcore / Crispy)
        root.addView(TextView(context).apply {
            text = "Audio Vibe & Speed Presets"
            setTextColor(theme.primaryTextColor)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, (8 * dp).toInt())
        })
        val vibeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * dp).toInt() }
        }
        val vibes = listOf(
            Triple("Normal", 1.0f, 1.0f),
            Triple("Slowed", 0.86f, 0.90f),
            Triple("Nightcore", 1.18f, 1.12f),
            Triple("Crisp 1.05x", 1.05f, 1.02f)
        )
        fun renderVibes() {
            vibeRow.removeAllViews()
            val curSpd = MusicPlayerController.state.value.playbackSpeed
            vibes.forEachIndexed { idx, (label, spd, ptch) ->
                val on = kotlin.math.abs(curSpd - spd) < 0.03f
                vibeRow.addView(TextView(context).apply {
                    text = label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(if (on) MusicThemeManager.ctaTextColor(theme) else theme.primaryTextColor)
                    background = if (on) MusicThemeManager.ctaDrawable(theme, 14f, dp) else MusicThemeManager.cardDrawable(theme, 14f, dp)
                    setPadding((6 * dp).toInt(), (9 * dp).toInt(), (6 * dp).toInt(), (9 * dp).toInt())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < vibes.lastIndex) marginEnd = (6 * dp).toInt()
                    }
                    setOnClickListener { v ->
                        MusicHaptics.confirm(v)
                        MusicPlayerController.setPlaybackSpeed(spd, ptch)
                        renderVibes()
                    }
                })
            }
        }
        renderVibes()
        root.addView(vibeRow)

        val gridContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        fun renderGrid() {
            gridContainer.removeAllViews()
            val curId = MusicThemeManager.getEqPreset(context)
            presets.chunked(2).forEach { pair ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (8 * dp).toInt() }
                }
                pair.forEachIndexed { idx, preset ->
                    val on = preset.id == curId
                    val card = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding((14 * dp).toInt(), (11 * dp).toInt(), (14 * dp).toInt(), (11 * dp).toInt())
                        background = if (on) {
                            MusicThemeManager.ctaDrawable(theme, 16f, dp)
                        } else {
                            MusicThemeManager.cardDrawable(theme, 16f, dp)
                        }
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx == 0) marginEnd = (8 * dp).toInt()
                        }
                        setOnClickListener { v ->
                            MusicHaptics.confirm(v)
                            MusicThemeManager.setEqPreset(context, preset.id)
                            MusicThemeManager.setBassBoost(context, preset.defaultBass)
                            bassSeek.progress = preset.defaultBass
                            applySaved(context)
                            renderGrid()
                        }
                    }
                    card.addView(TextView(context).apply {
                        text = if (on) "${preset.name} ✓" else preset.name
                        textSize = 13f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(if (on) Color.WHITE else theme.primaryTextColor)
                    })
                    card.addView(TextView(context).apply {
                        text = preset.desc
                        textSize = 10.5f
                        setTextColor(if (on) ColorUtils.setAlphaComponent(Color.WHITE, 215) else theme.mutedTextColor)
                    })
                    row.addView(card)
                }
                gridContainer.addView(row)
            }
        }
        renderGrid()
        root.addView(gridContainer)

        dialog.setContentView(root)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()
    }
}
