package com.dotwave.music.music

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.dotwave.music.R
import com.dotwave.music.download.OfflineDownloadManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Dedicated Artist Profile screen (Echo-Music & Nothing-OS inspired):
 * Verified Hero Banner + Follow + Play All / Shuffle / Radio + Expandable Bio +
 * Top Songs + Albums & Singles + Featured Playlists + Similar Artists.
 */
class ArtistProfileActivity : AppCompatActivity() {

    private lateinit var artist: MusicArtist
    private lateinit var theme: MusicTheme
    private var topSongs: List<MusicTrack> = emptyList()
    private lateinit var topTracksAdapter: MusicTrackAdapter
    private lateinit var albumsAdapter: MusicCollectionAdapter
    private lateinit var playlistsAdapter: MusicCollectionAdapter
    private lateinit var similarAdapter: MusicArtistAdapter

    private lateinit var heroBackdrop: ImageView
    private lateinit var artistAvatar: ImageView
    private lateinit var titleTv: TextView
    private lateinit var subtitleTv: TextView
    private lateinit var followBtn: TextView
    private lateinit var bioCard: LinearLayout
    private lateinit var bioBodyTv: TextView
    private lateinit var bioToggleTv: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var topSongsHeader: TextView
    private lateinit var albumsHeader: TextView
    private lateinit var albumsRv: RecyclerView
    private lateinit var playlistsHeader: TextView
    private lateinit var playlistsRv: RecyclerView
    private lateinit var similarHeader: TextView
    private lateinit var similarRv: RecyclerView
    private var bioExpanded = false

    companion object {
        private const val EXTRA_ID = "artist_id"
        private const val EXTRA_NAME = "artist_name"
        private const val EXTRA_IMAGE = "artist_image"

        fun launch(context: Context, artist: MusicArtist) {
            val intent = Intent(context, ArtistProfileActivity::class.java).apply {
                putExtra(EXTRA_ID, artist.id)
                putExtra(EXTRA_NAME, artist.name)
                putExtra(EXTRA_IMAGE, artist.imageUrl)
            }
            context.startActivity(intent)
        }

        fun launchByName(context: Context, name: String, imageUrl: String = "") {
            val clean = name.substringBefore(",").trim().ifBlank { name }
            if (clean.isBlank()) return
            launch(context, MusicArtist(id = clean, name = clean, imageUrl = imageUrl))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MusicPlayerController.init(this)

        val aId = intent.getStringExtra(EXTRA_ID).orEmpty()
        val aName = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "Artist" }
        val aImg = intent.getStringExtra(EXTRA_IMAGE).orEmpty()
        artist = MusicArtist(id = aId.ifBlank { aName }, name = aName, imageUrl = aImg)
        theme = MusicThemeManager.current(this)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = theme.isLight
            isAppearanceLightNavigationBars = theme.isLight
        }

        val dp = resources.displayMetrics.density
        val root = FrameLayout(this).apply {
            setBackgroundColor(theme.bgTopColor)
        }

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, (48 * dp).toInt())
        }

        // Hero Banner Wrap
        val heroWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (310 * dp).toInt()
            )
        }
        heroBackdrop = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRenderEffect(RenderEffect.createBlurEffect(48f, 48f, Shader.TileMode.CLAMP))
            } else {
                alpha = 0.45f
            }
        }
        heroWrap.addView(heroBackdrop)

        val heroScrim = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(theme.bgTopColor, 85),
                    ColorUtils.setAlphaComponent(theme.bgTopColor, 165),
                    theme.bgTopColor
                )
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        heroWrap.addView(heroScrim)

        val heroInner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            setPadding((18 * dp).toInt(), (48 * dp).toInt(), (18 * dp).toInt(), (14 * dp).toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val avatarCard = MaterialCardView(this).apply {
            radius = if (theme.uiArchitecture == "nothing_dots") 22f * dp else 58f * dp
            cardElevation = 10f * dp
            strokeWidth = (2f * dp).toInt().coerceAtLeast(1)
            strokeColor = theme.accentColor
            layoutParams = LinearLayout.LayoutParams((116 * dp).toInt(), (116 * dp).toInt()).apply {
                bottomMargin = (12 * dp).toInt()
            }
        }
        artistAvatar = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        avatarCard.addView(artistAvatar)
        heroInner.addView(avatarCard)

        heroInner.addView(TextView(this).apply {
            text = if (theme.isNothingMono) "● VERIFIED ARTIST" else "✓ VERIFIED ARTIST"
            textSize = 10f
            letterSpacing = 0.08f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.accentColor)
            setPadding((10 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt())
            background = MusicThemeManager.pillDrawable(
                ColorUtils.setAlphaComponent(theme.surfaceColor, 215),
                ColorUtils.setAlphaComponent(theme.accentColor, 150),
                12f,
                dp
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * dp).toInt() }
        })

        titleTv = TextView(this).apply {
            text = artist.name
            textSize = 25f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        heroInner.addView(titleTv)

        subtitleTv = TextView(this).apply {
            text = "Loading artist discography..."
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTextColor(theme.mutedTextColor)
            setPadding(0, (4 * dp).toInt(), 0, 0)
        }
        heroInner.addView(subtitleTv)
        heroWrap.addView(heroInner)
        content.addView(heroWrap)

        // Action Pills Row (Play All / Shuffle / Radio / Follow)
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((16 * dp).toInt(), (6 * dp).toInt(), (16 * dp).toInt(), (14 * dp).toInt())
        }
        val playAllBtn = TextView(this).apply {
            text = "▶ Play All"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(MusicThemeManager.ctaTextColor(theme))
            background = MusicThemeManager.ctaDrawable(theme, 20f, dp)
            setPadding((16 * dp).toInt(), (10 * dp).toInt(), (16 * dp).toInt(), (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.confirm(it)
                if (topSongs.isNotEmpty()) {
                    MusicPlayerController.playQueue(this@ArtistProfileActivity, topSongs, 0)
                    startActivity(Intent(this@ArtistProfileActivity, MusicPlayerActivity::class.java))
                }
            }
        }
        val shuffleBtn = TextView(this).apply {
            text = "Shuffle"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            background = MusicThemeManager.cardDrawable(theme, 20f, dp)
            setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.confirm(it)
                if (topSongs.isNotEmpty()) {
                    MusicPlayerController.playQueue(this@ArtistProfileActivity, topSongs.shuffled(), 0)
                    startActivity(Intent(this@ArtistProfileActivity, MusicPlayerActivity::class.java))
                }
            }
        }
        val radioBtn = TextView(this).apply {
            text = "Mix"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            background = MusicThemeManager.cardDrawable(theme, 20f, dp)
            setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.confirm(it)
                val first = topSongs.randomOrNull()
                if (first != null) {
                    MusicPlayerController.playQueue(this@ArtistProfileActivity, listOf(first), 0)
                    MusicFlowActivity.launch(this@ArtistProfileActivity, topSongs, 0)
                }
            }
        }
        followBtn = TextView(this).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
            setOnClickListener {
                MusicHaptics.confirm(it)
                MusicLibraryStore.toggleFollowArtist(this@ArtistProfileActivity, artist)
                refreshFollowButton(dp)
            }
        }
        refreshFollowButton(dp)
        actionsRow.addView(playAllBtn)
        actionsRow.addView(shuffleBtn)
        actionsRow.addView(radioBtn)
        actionsRow.addView(followBtn)
        content.addView(actionsRow)

        progressBar = ProgressBar(this).apply {
            indeterminateTintList = ColorStateList.valueOf(theme.accentColor)
            layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = (8 * dp).toInt()
                bottomMargin = (8 * dp).toInt()
            }
        }
        content.addView(progressBar)

        // Expandable Artist Bio Card (Echo-Music Wikipedia/SongDNA pattern)
        bioCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isVisible = false
            background = MusicThemeManager.cardDrawable(theme, 18f, dp)
            setPadding((16 * dp).toInt(), (14 * dp).toInt(), (16 * dp).toInt(), (14 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins((16 * dp).toInt(), 0, (16 * dp).toInt(), (14 * dp).toInt())
            }
        }
        bioCard.addView(TextView(this).apply {
            text = "ABOUT ARTIST"
            textSize = 10.5f
            letterSpacing = 0.08f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.accentColor)
            setPadding(0, 0, 0, (6 * dp).toInt())
        })
        bioBodyTv = TextView(this).apply {
            textSize = 13f
            setTextColor(theme.primaryTextColor)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(4f, 1.05f)
        }
        bioToggleTv = TextView(this).apply {
            text = "Read full biography ▾"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.accentColor)
            setPadding(0, (8 * dp).toInt(), 0, 0)
        }
        bioCard.setOnClickListener {
            MusicHaptics.tick(it)
            bioExpanded = !bioExpanded
            bioBodyTv.maxLines = if (bioExpanded) 40 else 3
            bioToggleTv.text = if (bioExpanded) "Show less ▴" else "Read full biography ▾"
        }
        bioCard.addView(bioBodyTv)
        bioCard.addView(bioToggleTv)
        content.addView(bioCard)

        fun makeSectionHeader(label: String): TextView = TextView(this).apply {
            text = label
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding((18 * dp).toInt(), (8 * dp).toInt(), (18 * dp).toInt(), (8 * dp).toInt())
        }

        // Top Songs Section
        topSongsHeader = makeSectionHeader("Popular Tracks")
        topSongsHeader.isVisible = false
        content.addView(topSongsHeader)

        val topSongsRv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@ArtistProfileActivity)
            isNestedScrollingEnabled = false
            setPadding((12 * dp).toInt(), 0, (12 * dp).toInt(), (10 * dp).toInt())
            clipToPadding = false
        }
        topTracksAdapter = MusicTrackAdapter(
            items = emptyList(),
            onPlayClick = { _, pos ->
                if (topSongs.isNotEmpty()) {
                    MusicPlayerController.playQueue(this, topSongs, pos)
                    startActivity(Intent(this, MusicPlayerActivity::class.java))
                }
            },
            onLikeClick = { tr -> MusicPlayerController.toggleLike(this, tr) },
            onDownloadClick = { tr -> enqueueTrackDownload(tr) },
            onMoreClick = { tr -> DotWaveDialogs.showSongDetailsDialog(this, tr, tr.youtubeUrl.isNotBlank()) }
        )
        topSongsRv.adapter = topTracksAdapter
        content.addView(topSongsRv)

        // Albums & Singles Section
        albumsHeader = makeSectionHeader("Albums & Singles").apply { isVisible = false }
        content.addView(albumsHeader)
        albumsAdapter = MusicCollectionAdapter(emptyList()) { col -> openCollectionTracksSheet(col) }
        albumsRv = RecyclerView(this).apply {
            isVisible = false
            layoutManager = LinearLayoutManager(this@ArtistProfileActivity, LinearLayoutManager.HORIZONTAL, false)
            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), (14 * dp).toInt())
            clipToPadding = false
            adapter = albumsAdapter
        }
        content.addView(albumsRv)

        // Featured Playlists Section
        playlistsHeader = makeSectionHeader("Featured Playlists").apply { isVisible = false }
        content.addView(playlistsHeader)
        playlistsAdapter = MusicCollectionAdapter(emptyList()) { col -> openCollectionTracksSheet(col) }
        playlistsRv = RecyclerView(this).apply {
            isVisible = false
            layoutManager = LinearLayoutManager(this@ArtistProfileActivity, LinearLayoutManager.HORIZONTAL, false)
            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), (14 * dp).toInt())
            clipToPadding = false
            adapter = playlistsAdapter
        }
        content.addView(playlistsRv)

        // Similar Artists Section
        similarHeader = makeSectionHeader("Fans Also Like").apply { isVisible = false }
        content.addView(similarHeader)
        similarAdapter = MusicArtistAdapter(emptyList()) { sim ->
            launch(this, sim)
        }
        similarRv = RecyclerView(this).apply {
            isVisible = false
            layoutManager = LinearLayoutManager(this@ArtistProfileActivity, LinearLayoutManager.HORIZONTAL, false)
            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), (16 * dp).toInt())
            clipToPadding = false
            adapter = similarAdapter
        }
        content.addView(similarRv)

        scroll.addView(content)
        root.addView(scroll)

        // Floating Back Button
        val backBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_p_back)
            imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
            background = MusicThemeManager.pillDrawable(
                ColorUtils.setAlphaComponent(theme.surfaceColor, 220),
                theme.strokeColor,
                20f,
                dp
            )
            setPadding((10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
            layoutParams = FrameLayout.LayoutParams((42 * dp).toInt(), (42 * dp).toInt(), Gravity.TOP or Gravity.START)
            setOnClickListener {
                MusicHaptics.tick(it)
                finish()
            }
        }
        root.addView(backBtn)

        ViewCompat.setOnApplyWindowInsetsListener(backBtn) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()).top
            val lp = v.layoutParams as FrameLayout.LayoutParams
            lp.topMargin = top + (10 * dp).toInt()
            lp.marginStart = (14 * dp).toInt()
            v.layoutParams = lp
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            content.setPadding(0, 0, 0, bottom + (28 * dp).toInt())
            insets
        }

        setContentView(root)
        bindHeroImage(artist.imageUrl)
        loadArtistProfile()
        observePlaybackMeta()
    }

    private fun refreshFollowButton(dp: Float) {
        val followed = MusicLibraryStore.isArtistFollowed(this, artist.id, artist.name)
        followBtn.text = if (followed) "Following ✓" else "+ Follow"
        followBtn.setTextColor(if (followed) theme.accentColor else theme.primaryTextColor)
        followBtn.background = if (followed) {
            MusicThemeManager.pillDrawable(
                ColorUtils.setAlphaComponent(theme.accentColor, 36),
                theme.accentColor,
                20f,
                dp
            )
        } else {
            MusicThemeManager.cardDrawable(theme, 20f, dp)
        }
    }

    private fun bindHeroImage(url: String) {
        if (url.isNotBlank()) {
            heroBackdrop.load(url) { crossfade(true); placeholder(R.drawable.ic_music) }
            artistAvatar.load(url) { crossfade(true); placeholder(R.drawable.ic_nexplay_music) }
        } else {
            artistAvatar.setImageResource(R.drawable.ic_nexplay_music)
            artistAvatar.imageTintList = ColorStateList.valueOf(theme.accentColor)
        }
    }

    private fun loadArtistProfile() {
        lifecycleScope.launch {
            val profile = MusicRepository.fetchArtistProfile(artist)
            if (isFinishing || isDestroyed) return@launch
            artist = profile.artist
            titleTv.text = profile.artist.name
            if (profile.artist.imageUrl.isNotBlank()) bindHeroImage(profile.artist.imageUrl)

            progressBar.isVisible = false
            val countInfo = if (profile.topSongs.isNotEmpty()) "${profile.topSongs.size} Tracks" else ""
            subtitleTv.text = listOf(profile.followersLabel, countInfo).filter { it.isNotBlank() }.joinToString("  •  ")

            if (profile.bio.isNotBlank()) {
                bioBodyTv.text = profile.bio
                bioCard.isVisible = true
            }

            topSongs = profile.topSongs
            topSongsHeader.isVisible = topSongs.isNotEmpty()
            topTracksAdapter.update(topSongs)

            if (profile.albums.isNotEmpty()) {
                albumsHeader.isVisible = true
                albumsRv.isVisible = true
                albumsAdapter.update(profile.albums)
            }
            if (profile.playlists.isNotEmpty()) {
                playlistsHeader.isVisible = true
                playlistsRv.isVisible = true
                playlistsAdapter.update(profile.playlists)
            }
            if (profile.similarArtists.isNotEmpty()) {
                similarHeader.isVisible = true
                similarRv.isVisible = true
                similarAdapter.update(profile.similarArtists)
            }
        }
    }

    private fun observePlaybackMeta() {
        lifecycleScope.launch {
            MusicPlayerController.state.collectLatest { st ->
                topTracksAdapter.updatePlaybackMeta(
                    trackId = st.currentTrack?.id.orEmpty(),
                    playing = st.isPlaying,
                    liked = st.likedIds
                )
            }
        }
    }

    private fun enqueueTrackDownload(tr: MusicTrack) {
        val target = tr.downloadTargetUrl()
        if (target.isBlank() || tr.localUri.isNotBlank()) {
            Toast.makeText(this, "Download unavailable for this item", Toast.LENGTH_SHORT).show()
            return
        }
        OfflineDownloadManager.enqueueDownload(
            context = this,
            title = tr.title,
            showTitle = tr.artist,
            posterUrl = tr.imageUrl,
            streamUrl = target,
            referer = "",
            subtitles = emptyList(),
            isShort = false,
            isAudio = true
        )
        Toast.makeText(this, "Downloading ${tr.title}", Toast.LENGTH_SHORT).show()
    }

    private fun openCollectionTracksSheet(col: MusicCollection) {
        val dp = resources.displayMetrics.density
        val dialog = BottomSheetDialog(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val r = 24f * dp
            background = GradientDrawable().apply {
                setColor(MusicThemeManager.modalColor(theme))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setStroke((1f * dp).toInt().coerceAtLeast(1), theme.strokeColor)
            }
            setPadding((16 * dp).toInt(), (18 * dp).toInt(), (16 * dp).toInt(), (24 * dp).toInt())
        }
        sheet.addView(TextView(this).apply {
            text = col.title
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
        })
        val sub = TextView(this).apply {
            text = "Loading tracks..."
            textSize = 12f
            setTextColor(theme.mutedTextColor)
            setPadding(0, (2 * dp).toInt(), 0, (12 * dp).toInt())
        }
        sheet.addView(sub)

        val rv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@ArtistProfileActivity)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (380 * dp).toInt()
            )
        }
        var colTracks: List<MusicTrack> = emptyList()
        val colAdapter = MusicTrackAdapter(
            items = emptyList(),
            onPlayClick = { _, pos ->
                if (colTracks.isNotEmpty()) {
                    MusicPlayerController.playQueue(this, colTracks, pos)
                    startActivity(Intent(this, MusicPlayerActivity::class.java))
                    dialog.dismiss()
                }
            },
            onLikeClick = { tr -> MusicPlayerController.toggleLike(this, tr) },
            onDownloadClick = { tr -> enqueueTrackDownload(tr) },
            onMoreClick = { tr -> DotWaveDialogs.showSongDetailsDialog(this, tr, tr.youtubeUrl.isNotBlank()) }
        )
        rv.adapter = colAdapter
        sheet.addView(rv)

        dialog.setContentView(sheet)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()

        lifecycleScope.launch {
            colTracks = MusicRepository.fetchCollectionTracks(col.id, col.type)
            if (!isFinishing) {
                sub.text = if (colTracks.isNotEmpty()) "${colTracks.size} tracks" else "No tracks found"
                colAdapter.update(colTracks)
            }
        }
    }
}
