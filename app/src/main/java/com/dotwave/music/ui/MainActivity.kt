package com.dotwave.music.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.palette.graphics.Palette
import coil.load
import com.dotwave.music.R
import com.dotwave.music.databinding.ActivityMainBinding
import com.dotwave.music.music.DotBorderDrawable
import com.dotwave.music.music.MusicHaptics
import com.dotwave.music.music.MusicPlayerController
import com.dotwave.music.music.MusicTheme
import com.dotwave.music.music.MusicThemeManager
import com.dotwave.music.music.NowPlayingSheet
import com.dotwave.music.music.PolygonCookieDrawable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var suppressNavListener: Boolean = false
    private var lastHomeBackPressMs: Long = 0L
    private var lastNavBottomInset: Int = 0
    private var miniDynamicAccent: Int = 0

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.modeSwitchEdgeBtn.visibility = View.GONE

        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNav) { _, insets ->
            lastNavBottomInset = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            applyThemeChrome()
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            val prefs = getSharedPreferences("nexplay_settings", MODE_PRIVATE)
            if (!prefs.getBoolean("asked_notif_perm", false)) {
                prefs.edit().putBoolean("asked_notif_perm", true).apply()
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setupBottomNav()
        setupMiniPlayer()
        switchToMusicMode("discover")
        applyThemeChrome()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val frag = supportFragmentManager.findFragmentByTag("music") as? MusicFragment
                if (frag != null && frag.handleBackPress()) return
                if (binding.bottomNav.selectedItemId != R.id.nav_music_discover) {
                    binding.bottomNav.selectedItemId = R.id.nav_music_discover
                    return
                }
                val now = SystemClock.elapsedRealtime()
                if (now - lastHomeBackPressMs < 1800L) {
                    finish()
                } else {
                    lastHomeBackPressMs = now
                    Toast.makeText(this@MainActivity, "Press back again to exit Orvi", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    private fun setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            if (suppressNavListener) return@setOnItemSelectedListener true
            MusicHaptics.tick(binding.bottomNav)
            animateBottomNavSelection(item.itemId)
            when (item.itemId) {
                R.id.nav_music_discover -> showMusicSection("discover")
                R.id.nav_music_search -> showMusicSection("search")
                R.id.nav_music_library -> showMusicSection("library")
                R.id.nav_music_downloads -> showMusicSection("downloads")
                R.id.nav_music_settings -> showMusicSection("settings")
                else -> showMusicSection("discover")
            }
            true
        }
    }

    private fun animateBottomNavSelection(itemId: Int) {
        val tabView = binding.bottomNav.findViewById<View>(itemId) ?: return
        val dp = resources.displayMetrics.density
        val style = MusicThemeManager.getMusicBottomStyle(this)
        tabView.animate().cancel()
        tabView.rotation = 0f
        tabView.translationY = 0f
        tabView.scaleX = 1f
        tabView.scaleY = 1f
        tabView.alpha = 1f
        when (style) {
            "minimal" -> {
                tabView.scaleX = 0.84f
                tabView.scaleY = 0.84f
                tabView.animate().scaleX(1f).scaleY(1f).setDuration(260L)
                    .setInterpolator(android.view.animation.OvershootInterpolator(2.2f)).start()
            }
            "signature" -> {
                tabView.animate().translationY(-5f * dp).scaleX(1.08f).scaleY(1.08f).setDuration(140L)
                    .withEndAction {
                        tabView.animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(180L).start()
                    }.start()
            }
            "liquid_glass" -> {
                tabView.scaleX = 1.18f
                tabView.scaleY = 0.86f
                tabView.animate().scaleX(1f).scaleY(1f).setDuration(280L)
                    .setInterpolator(android.view.animation.OvershootInterpolator(1.8f)).start()
            }
            "aurora_pill" -> {
                tabView.rotation = -10f
                tabView.scaleX = 1.10f
                tabView.scaleY = 1.10f
                tabView.animate().rotation(0f).scaleX(1f).scaleY(1f).setDuration(260L)
                    .setInterpolator(android.view.animation.OvershootInterpolator(1.5f)).start()
            }
            "dynamic_pill" -> {
                tabView.scaleX = 0.88f
                tabView.scaleY = 0.88f
                tabView.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120L)
                    .withEndAction {
                        tabView.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                    }.start()
            }
            "edge_dock" -> {
                tabView.translationY = 6f * dp
                tabView.alpha = 0.65f
                tabView.animate().translationY(0f).alpha(1f).setDuration(200L).start()
            }
            "neo_split" -> {
                tabView.scaleX = 1.15f
                tabView.scaleY = 1.15f
                tabView.animate().scaleX(1f).scaleY(1f).setDuration(180L).start()
            }
            else -> {
                tabView.alpha = 0.72f
                tabView.scaleX = 0.92f
                tabView.scaleY = 0.92f
                tabView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180L).start()
            }
        }
    }

    private fun showMusicSection(section: String) {
        val frag = (supportFragmentManager.findFragmentByTag("music") as? MusicFragment)
            ?: MusicFragment().also {
                supportFragmentManager.beginTransaction()
                    .replace(R.id.fragmentContainer, it, "music")
                    .commitNow()
            }
        frag.setMusicSection(section)
    }

    fun switchToMusicMode(section: String = "discover") {
        val targetMenuId = when (section) {
            "search" -> R.id.nav_music_search
            "library" -> R.id.nav_music_library
            "downloads" -> R.id.nav_music_downloads
            "settings" -> R.id.nav_music_settings
            else -> R.id.nav_music_discover
        }
        suppressNavListener = true
        binding.bottomNav.selectedItemId = targetMenuId
        suppressNavListener = false
        showMusicSection(section)
    }

    fun openMusicSettingsSection() = switchToMusicMode("settings")
    fun openDownloadsSection() = switchToMusicMode("downloads")
    fun toggleAppMode() {
        Toast.makeText(this, "Orvi • Nothing OS Edition", Toast.LENGTH_SHORT).show()
    }

    @Suppress("DEPRECATION")
    fun applyThemeChrome() {
        val density = resources.displayMetrics.density
        val mt = MusicThemeManager.current(this)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val ctrl = WindowCompat.getInsetsController(window, window.decorView)
        ctrl.isAppearanceLightStatusBars = mt.isLight
        ctrl.isAppearanceLightNavigationBars = mt.isLight
        binding.main.background = MusicThemeManager.screenBackgroundDrawable(mt)
        binding.fragmentContainer.setBackgroundColor(Color.TRANSPARENT)

        val effectiveBottom = MusicThemeManager.getMusicBottomStyle(this)
        binding.bottomNav.labelVisibilityMode = com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_SELECTED
        binding.bottomNav.itemPaddingTop = (6 * density).toInt()
        binding.bottomNav.itemPaddingBottom = (6 * density).toInt()
        binding.bottomNav.itemIconSize = (22 * density).toInt()
        val padH = (10 * density).toInt()
        val padV = (6 * density).toInt()
        val lp = binding.bottomNav.layoutParams as? ViewGroup.MarginLayoutParams
        if (lp != null) {
            when (effectiveBottom) {
                "dynamic_pill" -> {
                    lp.marginStart = (22 * density).toInt()
                    lp.marginEnd = (22 * density).toInt()
                    lp.bottomMargin = lastNavBottomInset + (5 * density).toInt()
                    lp.height = (62 * density).toInt()
                    binding.bottomNav.setPadding(padH, padV, padH, padV)
                }
                "edge_dock", "monolith_bar" -> {
                    lp.marginStart = 0
                    lp.marginEnd = 0
                    lp.bottomMargin = 0
                    lp.height = (64 * density).toInt() + lastNavBottomInset
                    binding.bottomNav.setPadding(padH, padV, padH, padV + lastNavBottomInset)
                }
                else -> {
                    lp.marginStart = (14 * density).toInt()
                    lp.marginEnd = (14 * density).toInt()
                    lp.bottomMargin = lastNavBottomInset + (5 * density).toInt()
                    lp.height = (64 * density).toInt()
                    binding.bottomNav.setPadding(padH, padV, padH, padV)
                }
            }
            binding.bottomNav.layoutParams = lp
        }

        binding.bottomNav.isItemHorizontalTranslationEnabled = false
        val liquidGlassOn = MusicThemeManager.isLiquidGlassEnabled(this)
        val hairlineRim = if (mt.isLight) Color.parseColor("#D4D4DE") else ColorUtils.setAlphaComponent(Color.WHITE, 32)
        binding.bottomNav.background = when {
            effectiveBottom == "neo_split" -> GradientDrawable().apply {
                setColor(mt.surfaceColor)
                cornerRadius = 16f * density
                setStroke((1.5f * density).toInt().coerceAtLeast(1), mt.accentColor)
            }
            effectiveBottom == "monolith_bar" -> GradientDrawable().apply {
                setColor(mt.bgTopColor)
                setStroke((1f * density).toInt().coerceAtLeast(1), mt.strokeColor)
            }
            mt.isNothingMono -> DotBorderDrawable(
                fillColor = mt.surfaceColor,
                dotStrokeColor = mt.strokeColor,
                radiusDp = 28f,
                density = density,
                dotSizeDp = 1.5f,
                dotGapDp = 3.6f
            )
            effectiveBottom == "liquid_glass" || (liquidGlassOn && effectiveBottom == "signature") -> GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    if (mt.isLight) Color.parseColor("#F4FFFFFF") else ColorUtils.setAlphaComponent(ColorUtils.blendARGB(mt.elevatedColor, Color.WHITE, 0.08f), 220),
                    if (mt.isLight) Color.parseColor("#E6F4F6FA") else ColorUtils.setAlphaComponent(mt.surfaceColor, 212)
                )
            ).apply {
                cornerRadius = 30f * density
                setStroke((1f * density).toInt().coerceAtLeast(1), hairlineRim)
            }
            effectiveBottom == "aurora_pill" -> GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    ColorUtils.setAlphaComponent(ColorUtils.blendARGB(mt.surfaceColor, mt.accentColor, 0.14f), 240),
                    ColorUtils.setAlphaComponent(ColorUtils.blendARGB(mt.elevatedColor, mt.accentEndColor, 0.14f), 240)
                )
            ).apply {
                cornerRadius = 30f * density
                setStroke((1f * density).toInt().coerceAtLeast(1), hairlineRim)
            }
            effectiveBottom == "edge_dock" -> GradientDrawable().apply {
                setColor(ColorUtils.setAlphaComponent(mt.surfaceColor, 246))
                val r = 20f * density
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setStroke((1f * density).toInt().coerceAtLeast(1), hairlineRim)
            }
            else -> GradientDrawable().apply {
                setColor(ColorUtils.setAlphaComponent(mt.surfaceColor, 244))
                cornerRadius = 28f * density
                setStroke((1f * density).toInt().coerceAtLeast(1), hairlineRim)
            }
        }

        val navTint = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(mt.accentColor, mt.mutedTextColor)
        )
        binding.bottomNav.itemIconTintList = navTint
        binding.bottomNav.itemTextColor = navTint

        applyMusicMiniPlayerTheme(mt, density)
        if (miniDynamicAccent != 0) applyDynamicMiniTint(miniDynamicAccent)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupMiniPlayer() {
        MusicPlayerController.init(this)
        MusicPlayerController.restoreLastSessionIfEmpty(this)
        val swipeSlop = ViewConfiguration.get(this).scaledTouchSlop
        var miniDownX = 0f
        var miniDownY = 0f
        var swipeAxis = 0
        binding.miniPlayerCard.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    miniDownX = ev.rawX
                    miniDownY = ev.rawY
                    swipeAxis = 0
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - miniDownX
                    val dy = ev.rawY - miniDownY
                    if (swipeAxis == 0 && (kotlin.math.abs(dx) > swipeSlop * 1.4f || kotlin.math.abs(dy) > swipeSlop * 1.4f)) {
                        swipeAxis = if (kotlin.math.abs(dy) > kotlin.math.abs(dx)) 2 else 1
                    }
                    when (swipeAxis) {
                        1 -> {
                            v.translationX = (dx * 0.45f).coerceIn(-120f, 120f)
                            true
                        }
                        2 -> {
                            if (dy < 0f) v.translationY = (dy * 0.35f).coerceIn(-90f, 0f)
                            true
                        }
                        else -> false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = ev.rawX - miniDownX
                    val dy = ev.rawY - miniDownY
                    v.animate().translationX(0f).translationY(0f).setDuration(180).start()
                    if (swipeAxis == 1) {
                        if (dx < -90f) {
                            MusicHaptics.confirm(v)
                            MusicPlayerController.skipNext()
                        } else if (dx > 90f) {
                            MusicHaptics.confirm(v)
                            MusicPlayerController.skipPrevious()
                        }
                        swipeAxis = 0
                        true
                    } else if (swipeAxis == 2) {
                        if (dy < -75f) {
                            MusicHaptics.confirm(v)
                            NowPlayingSheet.show(this, this)
                        }
                        swipeAxis = 0
                        true
                    } else false
                }
                else -> false
            }
        }
        binding.miniPlayerCard.setOnClickListener {
            MusicHaptics.tick(it)
            NowPlayingSheet.show(this, this)
        }
        binding.miniPrev.setOnClickListener {
            MusicHaptics.click(it)
            MusicPlayerController.skipPrevious()
        }
        binding.miniPlayPauseWrap.setOnClickListener {
            MusicHaptics.click(it)
            MusicPlayerController.togglePlayPause()
        }
        binding.miniPlayPause.setOnClickListener {
            MusicHaptics.click(it)
            MusicPlayerController.togglePlayPause()
        }
        binding.miniNext.setOnClickListener {
            MusicHaptics.click(it)
            MusicPlayerController.skipNext()
        }
        binding.miniClose.setOnClickListener {
            MusicHaptics.confirm(it)
            MusicPlayerController.stopAndClear()
        }

        var lastMiniArtUrl = ""
        lifecycleScope.launch {
            MusicPlayerController.state.collectLatest { st ->
                val tr = st.currentTrack
                if (tr == null) {
                    lastMiniArtUrl = ""
                    miniDynamicAccent = 0
                    binding.miniPlayerCard.visibility = View.GONE
                    return@collectLatest
                }
                binding.miniPlayerCard.visibility = View.VISIBLE
                binding.miniTitle.text = tr.title
                binding.miniArtist.text = when {
                    st.isBuffering -> "Buffering stream..."
                    st.videoOptions.isNotEmpty() -> "${tr.artist} • Video"
                    else -> tr.artist
                }
                binding.miniPlayPause.setImageResource(
                    if (st.isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow_solid
                )
                val dur = st.durationMs.coerceAtLeast(1L)
                val progVal = ((st.positionMs * 1000L) / dur).toInt().coerceIn(0, 1000)
                binding.miniProgress.progress = progVal
                binding.miniProgress.secondaryProgress = ((st.bufferedPositionMs * 1000L) / dur).toInt().coerceIn(0, 1000)
                binding.miniArtRing.progress = progVal
                if (tr.imageUrl != lastMiniArtUrl) {
                    lastMiniArtUrl = tr.imageUrl
                    if (tr.imageUrl.isNotBlank()) {
                        binding.miniArt.imageTintList = null
                        binding.miniArt.load(tr.imageUrl) {
                            crossfade(true)
                            allowHardware(false)
                            placeholder(R.drawable.ic_music)
                            listener(onSuccess = { _, result ->
                                val bmp = (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                                if (bmp != null && MusicThemeManager.isDynamicArtworkColors(this@MainActivity)) {
                                    Palette.from(bmp).generate { pal ->
                                        val tintCol = pal?.vibrantSwatch?.rgb
                                            ?: pal?.mutedSwatch?.rgb
                                            ?: pal?.dominantSwatch?.rgb
                                            ?: 0
                                        if (tintCol != 0 && !isFinishing && !isDestroyed) {
                                            miniDynamicAccent = tintCol
                                            applyDynamicMiniTint(tintCol)
                                        }
                                    }
                                }
                            })
                        }
                    } else {
                        miniDynamicAccent = 0
                        binding.miniArt.setImageResource(R.drawable.ic_music)
                        binding.miniArt.imageTintList = ColorStateList.valueOf(MusicThemeManager.current(this@MainActivity).accentColor)
                    }
                }
            }
        }
    }

    private fun applyDynamicMiniTint(artColor: Int) {
        val mt = MusicThemeManager.current(this)
        if (mt.isNothingMono) return
        val style = MusicThemeManager.getMiniBgStyle(this)
        if (style == "oled" || (!MusicThemeManager.isDynamicArtworkColors(this) && style != "dynamic")) return
        val density = resources.displayMetrics.density
        val blendFill = ColorUtils.blendARGB(mt.surfaceColor, artColor, if (mt.isLight) 0.14f else 0.24f)
        val rim = ColorUtils.setAlphaComponent(artColor, 180)
        binding.miniPlayerCard.background = GradientDrawable().apply {
            setColor(ColorUtils.setAlphaComponent(blendFill, if (mt.isLight) 244 else 236))
            cornerRadius = 26f * density
            setStroke((1.3f * density).toInt().coerceAtLeast(1), rim)
        }
    }

    private fun applyMusicMiniPlayerTheme(theme: MusicTheme, density: Float) {
        val miniStyle = MusicThemeManager.getMiniBgStyle(this)
        val liquidGlassOn = miniStyle == "glass" || (miniStyle == "follow" && MusicThemeManager.isLiquidGlassEnabled(this))
        val isVinylStudio = theme.uiArchitecture == "vinyl_studio" && miniStyle != "oled"
        val studioPaper = Color.parseColor("#FFFFFF")
        val studioInk = Color.parseColor("#111318")

        binding.miniPlayerCard.background = when {
            miniStyle == "oled" -> MusicThemeManager.pillDrawable(Color.parseColor("#000000"), Color.parseColor("#2A2A32"), 28f, density)
            theme.isNothingMono -> MusicThemeManager.dotCardDrawable(theme, 28f, density, highlighted = true)
            isVinylStudio -> MusicThemeManager.pillDrawable(studioPaper, Color.parseColor("#E3E7EF"), 24f, density)
            liquidGlassOn -> GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    if (theme.isLight) Color.parseColor("#ECFFFFFF") else ColorUtils.setAlphaComponent(ColorUtils.blendARGB(theme.elevatedColor, Color.WHITE, 0.16f), 192),
                    if (theme.isLight) Color.parseColor("#D0F3F6FC") else ColorUtils.setAlphaComponent(theme.surfaceColor, 174)
                )
            ).apply {
                cornerRadius = 28f * density
                setStroke((1.2f * density).toInt().coerceAtLeast(1), if (theme.isLight) Color.parseColor("#EEFFFFFF") else Color.parseColor("#52FFFFFF"))
            }
            else -> MusicThemeManager.cardDrawable(theme, 28f, density, highlighted = true)
        }
        binding.miniArtCard.strokeColor = if (isVinylStudio) studioInk else ColorUtils.setAlphaComponent(theme.accentColor, 200)
        binding.miniArtRing.dotMatrixMode = theme.isNothingMono
        binding.miniArtRing.ringColor = if (isVinylStudio) studioInk else theme.accentColor
        binding.miniArtRing.trackColor = ColorUtils.setAlphaComponent(theme.strokeColor, 190)
        binding.miniTitle.setTextColor(theme.primaryTextColor)
        binding.miniArtist.setTextColor(theme.mutedTextColor)
        binding.miniPrev.imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
        binding.miniPrev.background = if (theme.isNothingMono) {
            DotBorderDrawable(Color.TRANSPARENT, theme.strokeColor, 16f, density, 1.3f, 3.0f)
        } else null
        val useCookieMini = MusicThemeManager.isWavyPlayPause(this) && !theme.isNothingMono
        binding.miniPlayPauseWrap.background = when {
            useCookieMini -> PolygonCookieDrawable(if (isVinylStudio) studioInk else theme.accentColor, sides = 10, indent = 0.085f)
            isVinylStudio -> MusicThemeManager.pillDrawable(studioInk, Color.TRANSPARENT, 19f, density)
            theme.isNothingMono -> DotBorderDrawable(
                fillColor = if (theme.isLight) Color.parseColor("#0A0A0C") else Color.WHITE,
                dotStrokeColor = Color.parseColor("#D71921"),
                radiusDp = 19f,
                density = density,
                dotSizeDp = 1.8f,
                dotGapDp = 3.2f
            )
            else -> MusicThemeManager.ctaDrawable(theme, 19f, density)
        }
        binding.miniPlayPause.imageTintList = ColorStateList.valueOf(
            when {
                theme.isNothingMono -> if (theme.isLight) Color.WHITE else Color.BLACK
                isVinylStudio -> Color.WHITE
                else -> MusicThemeManager.ctaTextColor(theme)
            }
        )
        binding.miniNext.imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
        binding.miniNext.background = if (theme.isNothingMono) {
            DotBorderDrawable(Color.TRANSPARENT, theme.strokeColor, 16f, density, 1.3f, 3.0f)
        } else null
        binding.miniClose.imageTintList = ColorStateList.valueOf(theme.mutedTextColor)
        binding.miniProgress.visibility = View.GONE
    }
}
