package com.dotwave.music.music

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.dotwave.music.R
import kotlin.math.cos
import kotlin.math.sin

object DotWaveDialogs {

    data class ChoiceOption(
        val id: String,
        val title: String,
        val subtitle: String = "",
        val badge: String = ""
    )

    private fun createStyledDialog(ctx: Context, theme: MusicTheme, cancelable: Boolean = true): Pair<Dialog, LinearLayout> {
        val dp = ctx.resources.displayMetrics.density
        val dialog = Dialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(cancelable)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (18 * dp).toInt(), (20 * dp).toInt(), (16 * dp).toInt())
            background = if (theme.isNothingMono) {
                DotGridCardDrawable(theme.surfaceColor, theme.strokeColor, theme.primaryTextColor, 22f, dp)
            } else {
                MusicThemeManager.cardDrawable(theme, 22f, dp, highlighted = false).apply {
                    setColor(theme.surfaceColor)
                }
            }
        }
        return dialog to card
    }

    private fun finalizeAndShow(dialog: Dialog, card: LinearLayout, ctx: Context) {
        val dp = ctx.resources.displayMetrics.density
        val wrapper = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * dp).toInt(), (18 * dp).toInt(), (18 * dp).toInt(), (18 * dp).toInt())
            addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        dialog.setContentView(wrapper)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        card.alpha = 0f
        card.scaleX = 0.94f
        card.scaleY = 0.94f
        dialog.show()
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190L).start()
    }

    fun showSingleChoiceDialog(
        ctx: Context,
        title: String,
        subtitle: String = "",
        options: List<ChoiceOption>,
        selectedId: String,
        cancelable: Boolean = true,
        onSelect: (ChoiceOption) -> Unit
    ) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable)

        card.addView(TextView(ctx).apply {
            text = title
            textSize = 17.5f
            typeface = if (theme.isNothingMono) Typeface.MONOSPACE else Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
        })
        if (subtitle.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = subtitle
                textSize = 12f
                setTextColor(theme.mutedTextColor)
                setPadding(0, (4 * dp).toInt(), 0, (12 * dp).toInt())
            })
        } else {
            card.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(1, (10 * dp).toInt())
            })
        }

        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        options.forEach { opt ->
            val isSel = opt.id == selectedId
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((14 * dp).toInt(), (11 * dp).toInt(), (14 * dp).toInt(), (11 * dp).toInt())
                background = if (isSel) {
                    MusicThemeManager.pillDrawable(
                        ColorUtils.setAlphaComponent(theme.accentColor, if (theme.isLight) 26 else 40),
                        theme.accentColor,
                        14f,
                        dp
                    )
                } else {
                    MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.confirm(it)
                    dialog.dismiss()
                    onSelect(opt)
                }
            }
            val dot = View(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (isSel) theme.accentColor else ColorUtils.setAlphaComponent(theme.mutedTextColor, 90))
                }
                layoutParams = LinearLayout.LayoutParams((10 * dp).toInt(), (10 * dp).toInt()).apply {
                    marginEnd = (12 * dp).toInt()
                }
            }
            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(ctx).apply {
                text = opt.title
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isSel) theme.accentColor else theme.primaryTextColor)
            })
            if (opt.subtitle.isNotBlank()) {
                textCol.addView(TextView(ctx).apply {
                    text = opt.subtitle
                    textSize = 11.5f
                    setTextColor(theme.mutedTextColor)
                })
            }
            row.addView(dot)
            row.addView(textCol)
            if (opt.badge.isNotBlank() || isSel) {
                row.addView(TextView(ctx).apply {
                    text = if (isSel) "✓ ACTIVE" else opt.badge
                    textSize = 10f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (isSel) theme.accentColor else theme.mutedTextColor)
                })
            }
            listCol.addView(row)
        }

        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (options.size > 6) height = (360 * dp).toInt()
            }
            addView(listCol)
        }
        card.addView(scroll)

        if (cancelable) {
            card.addView(TextView(ctx).apply {
                text = "Close"
                textSize = 13f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.mutedTextColor)
                background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
                setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    dialog.dismiss()
                }
            })
        }

        finalizeAndShow(dialog, card, ctx)
    }

    fun showMultiChoiceDialog(
        ctx: Context,
        title: String,
        subtitle: String = "",
        options: List<ChoiceOption>,
        selectedIds: Set<String>,
        cancelable: Boolean = true,
        onConfirm: (Set<String>) -> Unit
    ) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable)
        val picked = selectedIds.toMutableSet()

        card.addView(TextView(ctx).apply {
            text = title
            textSize = 17.5f
            typeface = if (theme.isNothingMono) Typeface.MONOSPACE else Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
        })
        if (subtitle.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = subtitle
                textSize = 12f
                setTextColor(theme.mutedTextColor)
                setPadding(0, (4 * dp).toInt(), 0, (12 * dp).toInt())
            })
        } else {
            card.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(1, (10 * dp).toInt())
            })
        }

        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        fun rebuildRows() {
            listCol.removeAllViews()
            options.forEach { opt ->
                val isSel = picked.contains(opt.id)
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((14 * dp).toInt(), (11 * dp).toInt(), (14 * dp).toInt(), (11 * dp).toInt())
                    background = if (isSel) {
                        MusicThemeManager.pillDrawable(
                            ColorUtils.setAlphaComponent(theme.accentColor, if (theme.isLight) 26 else 40),
                            theme.accentColor,
                            14f,
                            dp
                        )
                    } else {
                        MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (8 * dp).toInt() }
                    setOnClickListener {
                        MusicHaptics.tick(it)
                        if (opt.id == "all") {
                            picked.clear()
                            picked.add("all")
                        } else {
                            picked.remove("all")
                            if (picked.contains(opt.id)) picked.remove(opt.id) else picked.add(opt.id)
                            if (picked.isEmpty()) picked.add("all")
                        }
                        rebuildRows()
                    }
                }
                val dot = View(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(if (isSel) theme.accentColor else ColorUtils.setAlphaComponent(theme.mutedTextColor, 90))
                    }
                    layoutParams = LinearLayout.LayoutParams((10 * dp).toInt(), (10 * dp).toInt()).apply {
                        marginEnd = (12 * dp).toInt()
                    }
                }
                val textCol = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                textCol.addView(TextView(ctx).apply {
                    text = opt.title
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (isSel) theme.accentColor else theme.primaryTextColor)
                })
                if (opt.subtitle.isNotBlank()) {
                    textCol.addView(TextView(ctx).apply {
                        text = opt.subtitle
                        textSize = 11.5f
                        setTextColor(theme.mutedTextColor)
                    })
                }
                row.addView(dot)
                row.addView(textCol)
                row.addView(TextView(ctx).apply {
                    text = if (isSel) "✓" else ""
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(theme.accentColor)
                })
                listCol.addView(row)
            }
        }
        rebuildRows()

        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (options.size > 6) height = (340 * dp).toInt()
            }
            addView(listCol)
        }
        card.addView(scroll)

        card.addView(TextView(ctx).apply {
            text = "Confirm Selection"
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(MusicThemeManager.ctaTextColor(theme))
            background = MusicThemeManager.ctaDrawable(theme, 14f, dp)
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.confirm(it)
                dialog.dismiss()
                onConfirm(picked.toSet())
            }
        })

        finalizeAndShow(dialog, card, ctx)
    }

    fun showTextInputDialog(
        ctx: Context,
        title: String,
        subtitle: String = "",
        hint: String,
        initialValue: String = "",
        positiveLabel: String = "Save",
        onConfirm: (String) -> Unit
    ) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable = true)

        card.addView(TextView(ctx).apply {
            text = title
            textSize = 17f
            typeface = if (theme.isNothingMono) Typeface.MONOSPACE else Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
        })
        if (subtitle.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = subtitle
                textSize = 12f
                setTextColor(theme.mutedTextColor)
                setPadding(0, (4 * dp).toInt(), 0, 0)
            })
        }

        val input = EditText(ctx).apply {
            setText(initialValue)
            this.hint = hint
            setHintTextColor(theme.mutedTextColor)
            setTextColor(theme.primaryTextColor)
            textSize = 14.5f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
            setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (14 * dp).toInt()
                bottomMargin = (16 * dp).toInt()
            }
            setSelection(text?.length ?: 0)
        }
        card.addView(input)

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        btnRow.addView(TextView(ctx).apply {
            text = "Cancel"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
            setPadding((18 * dp).toInt(), (10 * dp).toInt(), (18 * dp).toInt(), (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (10 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.tick(it)
                dialog.dismiss()
            }
        })
        btnRow.addView(TextView(ctx).apply {
            text = positiveLabel
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(MusicThemeManager.ctaTextColor(theme))
            background = MusicThemeManager.ctaDrawable(theme, 14f, dp)
            setPadding((20 * dp).toInt(), (10 * dp).toInt(), (20 * dp).toInt(), (10 * dp).toInt())
            setOnClickListener {
                val valStr = input.text?.toString()?.trim().orEmpty()
                if (valStr.isNotBlank()) {
                    MusicHaptics.confirm(it)
                    dialog.dismiss()
                    onConfirm(valStr)
                } else {
                    MusicHaptics.click(it)
                    input.error = "Required"
                }
            }
        })
        card.addView(btnRow)
        finalizeAndShow(dialog, card, ctx)
    }

    fun showConfirmDialog(
        ctx: Context,
        title: String,
        message: String,
        confirmLabel: String = "Confirm",
        isDestructive: Boolean = false,
        onConfirm: () -> Unit
    ) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable = true)

        card.addView(TextView(ctx).apply {
            text = title
            textSize = 17f
            typeface = if (theme.isNothingMono) Typeface.MONOSPACE else Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
        })
        card.addView(TextView(ctx).apply {
            text = message
            textSize = 13f
            setTextColor(theme.mutedTextColor)
            setPadding(0, (8 * dp).toInt(), 0, (16 * dp).toInt())
        })

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        btnRow.addView(TextView(ctx).apply {
            text = "Cancel"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
            setPadding((18 * dp).toInt(), (10 * dp).toInt(), (18 * dp).toInt(), (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (10 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.tick(it)
                dialog.dismiss()
            }
        })
        val confirmBg = if (isDestructive) {
            MusicThemeManager.pillDrawable(Color.parseColor("#D71921"), Color.TRANSPARENT, 14f, dp)
        } else {
            MusicThemeManager.ctaDrawable(theme, 14f, dp)
        }
        btnRow.addView(TextView(ctx).apply {
            text = confirmLabel
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (isDestructive) Color.WHITE else MusicThemeManager.ctaTextColor(theme))
            background = confirmBg
            setPadding((20 * dp).toInt(), (10 * dp).toInt(), (20 * dp).toInt(), (10 * dp).toInt())
            setOnClickListener {
                MusicHaptics.confirm(it)
                dialog.dismiss()
                onConfirm()
            }
        })
        card.addView(btnRow)
        finalizeAndShow(dialog, card, ctx)
    }

    fun showSongDetailsDialog(ctx: Context, track: MusicTrack, videoAvailable: Boolean) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable = true)

        card.addView(TextView(ctx).apply {
            text = "SONG DETAILS"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.accentColor)
        })
        card.addView(TextView(ctx).apply {
            text = track.title
            textSize = 17.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (4 * dp).toInt(), 0, (12 * dp).toInt())
        })

        val rowsContainer = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        fun renderRows(singer: String, album: String, quality: String, duration: String, hasVid: Boolean) {
            rowsContainer.removeAllViews()
            val rows = listOf(
                "Singer / Artist" to singer.ifBlank { "Unknown Artist" },
                "Album / Movie" to album.ifBlank { "Single Track" },
                "Duration" to duration,
                "Audio Quality" to quality,
                "Music Video" to if (hasVid) "Available (HD)" else "Audio Only"
            )
            rows.forEach { (k, v) ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((12 * dp).toInt(), (9 * dp).toInt(), (12 * dp).toInt(), (9 * dp).toInt())
                    background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 12f, dp)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (7 * dp).toInt() }
                }
                row.addView(TextView(ctx).apply {
                    text = k
                    textSize = 12f
                    setTextColor(theme.mutedTextColor)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.42f)
                })
                row.addView(TextView(ctx).apply {
                    text = v
                    textSize = 12.5f
                    gravity = Gravity.END
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(theme.primaryTextColor)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.58f)
                })
                rowsContainer.addView(row)
            }
        }

        val initialDuration = if (track.durationSec > 0) track.formattedDuration() else "Auto"
        val initialQuality = if (track.bitrateKbps > 0) "${track.bitrateKbps} kbps HD" else "320 kbps HD"
        renderRows(track.artist, track.album, initialQuality, initialDuration, videoAvailable || track.youtubeUrl.isNotBlank())
        card.addView(rowsContainer)

        val quickRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * dp).toInt() }
        }
        val artistBtn = TextView(ctx).apply {
            text = "Artist Profile"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
            setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (8 * dp).toInt()
            }
            setOnClickListener {
                MusicHaptics.tick(it)
                dialog.dismiss()
                ArtistProfileActivity.launchByName(ctx, track.artist, track.imageUrl)
            }
        }
        val dnaBtn = TextView(ctx).apply {
            text = "Song DNA ✦"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.accentColor)
            background = MusicThemeManager.pillDrawable(
                ColorUtils.setAlphaComponent(theme.accentColor, 28),
                theme.accentColor,
                14f,
                dp
            )
            setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                MusicHaptics.confirm(it)
                dialog.dismiss()
                showSongDnaDialog(ctx, track)
            }
        }
        quickRow.addView(artistBtn)
        quickRow.addView(dnaBtn)
        card.addView(quickRow)

        card.addView(TextView(ctx).apply {
            text = "Done"
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(MusicThemeManager.ctaTextColor(theme))
            background = MusicThemeManager.ctaDrawable(theme, 14f, dp)
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.tick(it)
                dialog.dismiss()
            }
        })
        finalizeAndShow(dialog, card, ctx)

        if (track.album.isBlank() || track.album.equals("Single", true) || track.album.equals("Spotify", true)) {
            val mainHandler = Handler(Looper.getMainLooper())
            Thread {
                val enriched = kotlinx.coroutines.runBlocking {
                    val sp = if (track.id.startsWith("sp_")) SpotifySource.fetchTrackById(track.id) else null
                    val jio = MusicRepository.searchJioSaavnMatch(track.title, track.artist)
                    val am = MusicRepository.searchTracks("${track.title} ${track.artist}", 1, MusicSourceFilter.APPLE_MUSIC).firstOrNull()
                    val bestAlbum = listOfNotNull(jio?.album, am?.album, sp?.album, track.album)
                        .firstOrNull { it.isNotBlank() && !it.equals("Spotify", true) && !it.equals("Single", true) }
                        ?: track.album
                    val bestArtist = listOfNotNull(jio?.artist, sp?.artist, am?.artist, track.artist)
                        .firstOrNull { it.isNotBlank() && !it.equals("Spotify Artist", true) }
                        ?: track.artist
                    val bestDur = (jio?.durationSec ?: track.durationSec).let {
                        if (it > 0) String.format("%d:%02d", it / 60, it % 60) else initialDuration
                    }
                    Triple(bestArtist, bestAlbum, bestDur)
                }
                    mainHandler.post {
                        if (dialog.isShowing) {
                            renderRows(enriched.first, enriched.second, initialQuality, enriched.third, videoAvailable || track.youtubeUrl.isNotBlank())
                        }
                    }
                }.start()
            }
        }

    fun showSongDnaDialog(ctx: Context, track: MusicTrack) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable = true)

        card.addView(TextView(ctx).apply {
            text = "SONG DNA • BACKSTORY & BIO"
            textSize = 10.5f
            letterSpacing = 0.08f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.accentColor)
        })
        card.addView(TextView(ctx).apply {
            text = track.title
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (4 * dp).toInt(), 0, (2 * dp).toInt())
        })
        card.addView(TextView(ctx).apply {
            text = listOf(track.artist, track.album.takeIf { it.isNotBlank() }).filterNotNull().joinToString(" • ")
            textSize = 12.5f
            setTextColor(theme.mutedTextColor)
            setPadding(0, 0, 0, (12 * dp).toInt())
        })

        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (280 * dp).toInt()
            )
        }
        val body = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val statusTv = TextView(ctx).apply {
            text = "Analyzing Song DNA from Wikipedia & catalogs..."
            textSize = 13f
            setTextColor(theme.mutedTextColor)
        }
        body.addView(statusTv)
        scroll.addView(body)
        card.addView(scroll)

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * dp).toInt() }
        }
        btnRow.addView(TextView(ctx).apply {
            text = "Open Artist"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (8 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.tick(it)
                dialog.dismiss()
                ArtistProfileActivity.launchByName(ctx, track.artist, track.imageUrl)
            }
        })
        btnRow.addView(TextView(ctx).apply {
            text = "Done"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(MusicThemeManager.ctaTextColor(theme))
            background = MusicThemeManager.ctaDrawable(theme, 14f, dp)
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                MusicHaptics.tick(it)
                dialog.dismiss()
            }
        })
        card.addView(btnRow)
        finalizeAndShow(dialog, card, ctx)

        val mainHandler = Handler(Looper.getMainLooper())
        Thread {
            val dna = kotlinx.coroutines.runBlocking { SongDnaHelper.fetchSongDna(track) }
            mainHandler.post {
                if (!dialog.isShowing) return@post
                body.removeAllViews()
                if (dna.songStory.isNotBlank()) {
                    body.addView(TextView(ctx).apply {
                        text = dna.songStoryTitle.uppercase()
                        textSize = 10.5f
                        letterSpacing = 0.06f
                        typeface = Typeface.MONOSPACE
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(theme.accentColor)
                    })
                    body.addView(TextView(ctx).apply {
                        text = dna.songStory
                        textSize = 13f
                        setTextColor(theme.primaryTextColor)
                        setLineSpacing(4f, 1.05f)
                        setPadding(0, (4 * dp).toInt(), 0, (12 * dp).toInt())
                    })
                }
                if (dna.artistBio.isNotBlank()) {
                    body.addView(TextView(ctx).apply {
                        text = "ABOUT ${dna.artistName.uppercase()}"
                        textSize = 10.5f
                        letterSpacing = 0.06f
                        typeface = Typeface.MONOSPACE
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(theme.accentColor)
                    })
                    body.addView(TextView(ctx).apply {
                        text = dna.artistBio
                        textSize = 13f
                        setTextColor(theme.primaryTextColor)
                        setLineSpacing(4f, 1.05f)
                        setPadding(0, (4 * dp).toInt(), 0, (8 * dp).toInt())
                    })
                }
                if (dna.songStory.isBlank() && dna.artistBio.isBlank()) {
                    body.addView(TextView(ctx).apply {
                        text = "No Wikipedia story found for \"${track.title}\". Tap Open Artist below to explore ${track.artist}'s full discography & top tracks."
                        textSize = 13f
                        setTextColor(theme.mutedTextColor)
                    })
                }
            }
        }.start()
    }

    fun showListeningStatsDialog(ctx: Context) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val stats = MusicLibraryStore.getListeningStats(ctx)
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable = true)

        card.addView(TextView(ctx).apply {
            text = "LISTENING STATS • RECAP"
            textSize = 10.5f
            letterSpacing = 0.08f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.accentColor)
        })
        card.addView(TextView(ctx).apply {
            text = "Your Orvi Wrapped"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (2 * dp).toInt(), 0, (12 * dp).toInt())
        })

        val kpiRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * dp).toInt() }
        }
        fun addKpi(value: String, label: String, marginEndDp: Int = 8) {
            val box = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 16f, dp)
                setPadding((10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (marginEndDp > 0) marginEnd = (marginEndDp * dp).toInt()
                }
            }
            box.addView(TextView(ctx).apply {
                text = value
                textSize = 19f
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.accentColor)
            })
            box.addView(TextView(ctx).apply {
                text = label
                textSize = 11f
                setTextColor(theme.mutedTextColor)
            })
            kpiRow.addView(box)
        }
        addKpi("${stats.totalPlays}", "Tracks Played")
        val timeText = if (stats.totalMinutes >= 60) "${stats.totalMinutes / 60}h ${stats.totalMinutes % 60}m" else "${stats.totalMinutes}m"
        addKpi(timeText, "Time Listened", marginEndDp = 0)
        card.addView(kpiRow)

        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (230 * dp).toInt()
            )
        }
        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        if (stats.topArtists.isNotEmpty()) {
            listCol.addView(TextView(ctx).apply {
                text = "TOP ARTISTS (TAP TO OPEN)"
                textSize = 10.5f
                typeface = Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(theme.mutedTextColor)
                setPadding(0, 0, 0, (6 * dp).toInt())
            })
            stats.topArtists.forEach { (artName, cnt) ->
                listCol.addView(TextView(ctx).apply {
                    text = "$artName  •  $cnt plays"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(theme.primaryTextColor)
                    background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 12f, dp)
                    setPadding((12 * dp).toInt(), (9 * dp).toInt(), (12 * dp).toInt(), (9 * dp).toInt())
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = (6 * dp).toInt()
                    }
                    setOnClickListener {
                        MusicHaptics.tick(it)
                        dialog.dismiss()
                        ArtistProfileActivity.launchByName(ctx, artName)
                    }
                })
            }
        }
        if (stats.topTracks.isNotEmpty()) {
            listCol.addView(TextView(ctx).apply {
                text = "MOST REPLAYED TRACKS"
                textSize = 10.5f
                typeface = Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(theme.mutedTextColor)
                setPadding(0, (6 * dp).toInt(), 0, (6 * dp).toInt())
            })
            stats.topTracks.forEach { (tName, cnt) ->
                listCol.addView(TextView(ctx).apply {
                    text = "$tName  ($cnt×)"
                    textSize = 12.5f
                    setTextColor(theme.primaryTextColor)
                    setPadding((4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt())
                })
            }
        }
        if (stats.totalPlays == 0) {
            listCol.addView(TextView(ctx).apply {
                text = "Start playing music to build your on-device Listening Stats & Top Artists recap!"
                textSize = 13f
                setTextColor(theme.mutedTextColor)
            })
        }
        scroll.addView(listCol)
        card.addView(scroll)

        card.addView(TextView(ctx).apply {
            text = "Close"
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(MusicThemeManager.ctaTextColor(theme))
            background = MusicThemeManager.ctaDrawable(theme, 14f, dp)
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.tick(it)
                dialog.dismiss()
            }
        })
        finalizeAndShow(dialog, card, ctx)
    }

    fun showAnimatedSleepTimerDialog(ctx: Context, onChanged: ((Long) -> Unit)? = null) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable = true)

        card.addView(TextView(ctx).apply {
            text = "SLEEP TIMER"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.accentColor)
        })
        card.addView(TextView(ctx).apply {
            text = "Auto-Pause Playback"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (2 * dp).toInt(), 0, (12 * dp).toInt())
        })

        var totalTargetMs = MusicPlayerController.sleepTimerRemainingMs().coerceAtLeast(30 * 60_000L)
        val ringView = SleepTimerRingView(ctx).apply {
            accentColor = theme.accentColor
            trackColor = theme.strokeColor
            textColor = theme.primaryTextColor
            mutedColor = theme.mutedTextColor
            layoutParams = LinearLayout.LayoutParams((140 * dp).toInt(), (140 * dp).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * dp).toInt()
            }
        }
        card.addView(ringView)

        val presets = listOf(
            0 to "Off",
            5 to "5m",
            10 to "10m",
            15 to "15m",
            30 to "30m",
            45 to "45m",
            60 to "60m"
        )

        val chipRows = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        fun refreshChips() {
            chipRows.removeAllViews()
            val rem = MusicPlayerController.sleepTimerRemainingMs()
            presets.chunked(4).forEach { chunk ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (8 * dp).toInt() }
                }
                chunk.forEachIndexed { idx, (mins, label) ->
                    val isOffActive = mins == 0 && rem <= 0L
                    val isPresetNear = mins > 0 && rem in ((mins - 1) * 60_000L + 1L)..(mins * 60_000L + 1000L)
                    val active = isOffActive || isPresetNear
                    row.addView(TextView(ctx).apply {
                        text = label
                        textSize = 12.5f
                        gravity = Gravity.CENTER
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(if (active) MusicThemeManager.ctaTextColor(theme) else theme.primaryTextColor)
                        background = if (active) {
                            MusicThemeManager.ctaDrawable(theme, 14f, dp)
                        } else {
                            MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
                        }
                        setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx < chunk.lastIndex) marginEnd = (6 * dp).toInt()
                        }
                        setOnClickListener {
                            MusicHaptics.confirm(it)
                            MusicPlayerController.setSleepTimer(mins)
                            totalTargetMs = if (mins > 0) mins * 60_000L else 1L
                            ringView.pulseTransition()
                            refreshChips()
                            onChanged?.invoke(MusicPlayerController.sleepTimerRemainingMs())
                        }
                    })
                }
                if (chunk.size < 4) {
                    repeat(4 - chunk.size) {
                        row.addView(View(ctx).apply {
                            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                        })
                    }
                }
                chipRows.addView(row)
            }
        }
        refreshChips()
        card.addView(chipRows)

        card.addView(TextView(ctx).apply {
            text = "Done"
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
            setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.tick(it)
                dialog.dismiss()
            }
        })

        val handler = Handler(Looper.getMainLooper())
        val ticker = object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                val rem = MusicPlayerController.sleepTimerRemainingMs()
                if (rem > totalTargetMs) totalTargetMs = rem
                ringView.updateRemaining(rem, totalTargetMs)
                handler.postDelayed(this, 100L)
            }
        }
        dialog.setOnDismissListener { handler.removeCallbacksAndMessages(null) }
        finalizeAndShow(dialog, card, ctx)
        handler.post(ticker)
    }

    fun showCustomThemeCreatorDialog(ctx: Context, onApply: () -> Unit) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable = true)

        card.addView(TextView(ctx).apply {
            text = "CREATE CUSTOM THEME"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.accentColor)
        })
        card.addView(TextView(ctx).apply {
            text = "Design Your Own Orvi Look"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (2 * dp).toInt(), 0, (12 * dp).toInt())
        })

        var chosenLight = theme.isLight
        var chosenBg = theme.bgTopColor
        var chosenAccent = theme.accentColor

        val bgPresets = listOf(
            Triple("OLED Black", Color.parseColor("#000000"), false),
            Triple("Midnight Navy", Color.parseColor("#070B16"), false),
            Triple("Deep Plum", Color.parseColor("#12091C"), false),
            Triple("Forest Dark", Color.parseColor("#06130E"), false),
            Triple("Paper White", Color.parseColor("#F5F5F7"), true),
            Triple("Warm Ivory", Color.parseColor("#FAF6F0"), true),
            Triple("Ice Mist", Color.parseColor("#EFF5FF"), true)
        )
        val accentPresets = listOf(
            "Nothing Red" to Color.parseColor("#D71921"),
            "Emerald" to Color.parseColor("#10B981"),
            "Cobalt" to Color.parseColor("#3B82F6"),
            "Violet" to Color.parseColor("#A855F7"),
            "Amber" to Color.parseColor("#F59E0B"),
            "Cyan" to Color.parseColor("#06B6D4"),
            "Lime" to Color.parseColor("#C8F526"),
            "Rose" to Color.parseColor("#EC4899")
        )

        card.addView(TextView(ctx).apply {
            text = "Background Surface"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.mutedTextColor)
            setPadding(0, 0, 0, (6 * dp).toInt())
        })
        val bgWrap = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        fun renderBgChips() {
            bgWrap.removeAllViews()
            bgPresets.chunked(3).forEach { chunk ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (6 * dp).toInt() }
                }
                chunk.forEachIndexed { idx, (name, col, isL) ->
                    val sel = chosenBg == col
                    row.addView(TextView(ctx).apply {
                        text = name
                        textSize = 11f
                        gravity = Gravity.CENTER
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(if (isL) Color.BLACK else Color.WHITE)
                        background = MusicThemeManager.pillDrawable(col, if (sel) chosenAccent else theme.strokeColor, 12f, dp)
                        setPadding(0, (9 * dp).toInt(), 0, (9 * dp).toInt())
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx < chunk.lastIndex) marginEnd = (6 * dp).toInt()
                        }
                        setOnClickListener {
                            MusicHaptics.tick(it)
                            chosenBg = col
                            chosenLight = isL
                            renderBgChips()
                        }
                    })
                }
                bgWrap.addView(row)
            }
        }
        renderBgChips()
        card.addView(bgWrap)

        card.addView(TextView(ctx).apply {
            text = "Accent Color"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.mutedTextColor)
            setPadding(0, (10 * dp).toInt(), 0, (6 * dp).toInt())
        })
        val accWrap = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        fun renderAccChips() {
            accWrap.removeAllViews()
            accentPresets.chunked(4).forEach { chunk ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (6 * dp).toInt() }
                }
                chunk.forEachIndexed { idx, (name, col) ->
                    val sel = chosenAccent == col
                    val txtCol = if (ColorUtils.calculateLuminance(col) > 0.5) Color.BLACK else Color.WHITE
                    row.addView(TextView(ctx).apply {
                        text = if (sel) "✓ $name" else name
                        textSize = 10.5f
                        gravity = Gravity.CENTER
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(txtCol)
                        background = MusicThemeManager.pillDrawable(col, if (sel) Color.WHITE else Color.TRANSPARENT, 12f, dp)
                        setPadding(0, (9 * dp).toInt(), 0, (9 * dp).toInt())
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx < chunk.lastIndex) marginEnd = (6 * dp).toInt()
                        }
                        setOnClickListener {
                            MusicHaptics.tick(it)
                            chosenAccent = col
                            renderAccChips()
                            renderBgChips()
                        }
                    })
                }
                accWrap.addView(row)
            }
        }
        renderAccChips()
        card.addView(accWrap)

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * dp).toInt() }
        }
        btnRow.addView(TextView(ctx).apply {
            text = "Reset Default"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (8 * dp).toInt()
            }
            setOnClickListener {
                MusicHaptics.tick(it)
                MusicThemeManager.clearCustomTheme(ctx)
                dialog.dismiss()
                onApply()
            }
        })
        btnRow.addView(TextView(ctx).apply {
            text = "Apply Theme"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(MusicThemeManager.ctaTextColor(theme))
            background = MusicThemeManager.ctaDrawable(theme, 14f, dp)
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                MusicHaptics.confirm(it)
                MusicThemeManager.setCustomTheme(ctx, chosenBg, chosenAccent, chosenLight)
                dialog.dismiss()
                onApply()
            }
        })
        card.addView(btnRow)
        finalizeAndShow(dialog, card, ctx)
    }

    fun showIconGridPickerDialog(
        ctx: Context,
        selectedId: String,
        onSelect: (com.dotwave.music.theme.LauncherIconManager.AppIconOption) -> Unit
    ) {
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val (dialog, card) = createStyledDialog(ctx, theme, cancelable = true)

        card.addView(TextView(ctx).apply {
            text = "APP ICON"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.accentColor)
        })
        card.addView(TextView(ctx).apply {
            text = "Tap an Icon Style"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (2 * dp).toInt(), 0, (14 * dp).toInt())
        })

        val opts = com.dotwave.music.theme.LauncherIconManager.options
        opts.chunked(3).forEach { chunk ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * dp).toInt() }
            }
            chunk.forEachIndexed { idx, opt ->
                val isSel = opt.id == selectedId
                val cell = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding((6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt())
                    background = MusicThemeManager.pillDrawable(
                        if (isSel) ColorUtils.setAlphaComponent(theme.accentColor, 38) else theme.elevatedColor,
                        if (isSel) theme.accentColor else theme.strokeColor,
                        20f,
                        dp
                    )
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < chunk.lastIndex) marginEnd = (10 * dp).toInt()
                    }
                    setOnClickListener {
                        MusicHaptics.confirm(it)
                        dialog.dismiss()
                        onSelect(opt)
                    }
                }
                val iconCard = com.google.android.material.card.MaterialCardView(ctx).apply {
                    radius = 16f * dp
                    cardElevation = 0f
                    strokeWidth = (1.5f * dp).toInt().coerceAtLeast(1)
                    strokeColor = if (isSel) theme.accentColor else ColorUtils.setAlphaComponent(opt.ringEnd, 190)
                    setCardBackgroundColor(opt.ringStart)
                    layoutParams = LinearLayout.LayoutParams((58 * dp).toInt(), (58 * dp).toInt())
                }
                val iconStack = android.widget.FrameLayout(ctx).apply {
                    layoutParams = android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                val bgIv = android.widget.ImageView(ctx).apply {
                    setImageResource(opt.bgRes)
                    scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                    layoutParams = android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                val fgIv = android.widget.ImageView(ctx).apply {
                    setImageResource(opt.fgRes)
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    layoutParams = android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                iconStack.addView(bgIv)
                iconStack.addView(fgIv)
                iconCard.addView(iconStack)
                cell.addView(iconCard)
                cell.addView(TextView(ctx).apply {
                    text = opt.name.replace("Orvi ", "")
                    textSize = 10.5f
                    maxLines = 1
                    gravity = Gravity.CENTER
                    setTypeface(null, if (isSel) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(if (isSel) theme.accentColor else theme.primaryTextColor)
                    setPadding(0, (5 * dp).toInt(), 0, 0)
                })
                row.addView(cell)
            }
            card.addView(row)
        }

        card.addView(TextView(ctx).apply {
            text = "Close"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.mutedTextColor)
            background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
            setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.tick(it)
                dialog.dismiss()
            }
        })
        finalizeAndShow(dialog, card, ctx)
    }

    private class SleepTimerRingView(context: Context) : View(context) {
        private val dp = resources.displayMetrics.density
        var accentColor: Int = Color.parseColor("#D71921")
        var trackColor: Int = Color.parseColor("#2B2B33")
        var textColor: Int = Color.WHITE
        var mutedColor: Int = Color.GRAY

        private var remMs: Long = 0L
        private var totalMs: Long = 1L
        private var sweepPhase = 0f

        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f * dp
            strokeCap = Paint.Cap.ROUND
        }
        private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 24f * dp
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 10f * dp
            typeface = Typeface.MONOSPACE
        }
        private val rect = RectF()

        fun updateRemaining(remainingMs: Long, maxMs: Long) {
            remMs = remainingMs.coerceAtLeast(0L)
            totalMs = maxMs.coerceAtLeast(1L)
            sweepPhase = (sweepPhase + 0.14f) % (2f * Math.PI.toFloat())
            invalidate()
        }

        fun pulseTransition() {
            animate().scaleX(1.07f).scaleY(1.07f).setDuration(140L).withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(180L).start()
            }.start()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val cx = w / 2f
            val cy = h / 2f
            val radius = minOf(w, h) / 2f - 10f * dp
            rect.set(cx - radius, cy - radius, cx + radius, cy + radius)

            val frac = if (remMs > 0L) (remMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
            val dotCount = 32
            val activeDots = (frac * dotCount).toInt()
            for (i in 0 until dotCount) {
                val angle = Math.toRadians(-90.0 + (i * 360.0 / dotCount))
                val dx = cx + (radius * cos(angle)).toFloat()
                val dy = cy + (radius * sin(angle)).toFloat()
                val isHead = remMs > 0L && i == activeDots - 1
                dotPaint.color = when {
                    isHead -> accentColor
                    i < activeDots -> accentColor
                    else -> ColorUtils.setAlphaComponent(trackColor, 175)
                }
                val r = if (isHead) (2.8f + 0.7f * sin(sweepPhase)) * dp else 1.8f * dp
                canvas.drawCircle(dx, dy, r, dotPaint)
            }

            if (remMs > 0L) {
                arcPaint.color = ColorUtils.setAlphaComponent(accentColor, 65)
                canvas.drawArc(rect, -90f, frac * 360f, false, arcPaint)
            }

            timePaint.color = textColor
            val totalSec = (remMs / 1000L).toInt()
            val timeText = if (remMs > 0L) {
                String.format("%02d:%02d", totalSec / 60, totalSec % 60)
            } else {
                "OFF"
            }
            canvas.drawText(timeText, cx, cy + 5f * dp, timePaint)

            labelPaint.color = if (remMs > 0L) accentColor else mutedColor
            canvas.drawText(if (remMs > 0L) "COUNTING" else "INACTIVE", cx, cy + 23f * dp, labelPaint)
        }
    }
}
