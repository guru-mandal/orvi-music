package com.dotwave.music.ui

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.StatFs
import android.text.Editable
import android.text.TextWatcher
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.io.File
import java.util.Calendar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.dotwave.music.R
import com.dotwave.music.databinding.FragmentMusicBinding
import com.dotwave.music.download.DownloadStatus
import com.dotwave.music.download.OfflineDownloadManager
import com.dotwave.music.music.*
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MusicFragment : Fragment(R.layout.fragment_music) {

    private var _binding: FragmentMusicBinding? = null
    private val binding get() = _binding!!

    private lateinit var heroAdapter: MusicHeroAdapter
    private lateinit var artistAdapter: MusicArtistAdapter
    private lateinit var collectionAdapter: MusicCollectionAdapter
    private lateinit var videoAdapter: MusicVideoAdapter
    private lateinit var trackAdapter: MusicTrackAdapter

    private var homeFeed: MusicHomeFeed? = null
    private var homeVideos: List<MusicTrack> = emptyList()
    private var visibleTracks: List<MusicTrack> = emptyList()
    private var baseLibraryTracks: List<MusicTrack> = emptyList()
    private var selectedMood: String = "Trending"
    private var homeCategory: String = "all"          // all | music | videos
    private var searchCategory: String = "all"        // all | songs | videos | artists
    private var activeSection: String = "discover"    // discover | search | library | downloads | settings
    private var libraryTab: String = "liked"          // liked | playlists | artists | recent
    private var librarySortMode: String = "recent"    // recent | title | duration
    private var downloadsTab: String = "all"          // all | active | completed | failed
    private var openedUserPlaylistId: String = ""
    private var openedArtist: MusicArtist? = null
    private var sourceFilter: MusicSourceFilter = MusicSourceFilter.JIOSAAVN
    private var searchJob: Job? = null
    private var searchGeneration: Long = 0L
    private var endlessPage: Int = 0
    private var lastPersonalizedTrackId: String = ""
    private var cachedArtistsList: List<MusicArtist> = emptyList()
    private var isLoadingMore: Boolean = false
    private var inlineDetailActive: Boolean = false
    private var detailIsArtist: Boolean = false
    private var fullListMode: Boolean = false
    private var themeAdaptersDirty: Boolean = false
    private var settingsCategory: String = "all"      // all | appearance | audio | video | storage
    private var settingsQuery: String = ""
    private val scrollYBySection = HashMap<String, Int>()

    private val cinemaVideoResultLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (data != null) {
            val pos = data.getLongExtra("exitPositionMs", -1L)
            val wasPlaying = data.getBooleanExtra("wasPlaying", false)
            if (pos >= 0L) {
                MusicPlayerController.returnFromVideoHandoff(pos, wasPlaying)
            }
        }
    }

    private val endlessQueries = listOf(
        "Viral Hindi Songs 2026",
        "Late Night Romantic Bollywood",
        "Punjabi Bhangra Hits",
        "Soulful Unplugged Hindi",
        "High Energy Workout Hits",
        "90s Bollywood Classics",
        "Global Pop Hits 2026",
        "Hindi LoFi Slowed Reverb"
    )

    private var cachedDeviceAudio: List<MusicTrack> = emptyList()

    private fun requiredAudioPermission(): String =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            android.Manifest.permission.READ_MEDIA_AUDIO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun hasAudioPermission(ctx: Context): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(
            ctx,
            requiredAudioPermission()
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private val audioPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && isAdded) {
            fetchDeviceAudioTracks()
        } else if (isAdded) {
            Toast.makeText(requireContext(), "Audio permission needed to load device songs", Toast.LENGTH_SHORT).show()
        }
    }

    private val localAudioPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && isAdded) {
            MusicPlayerController.playLocalAudioUri(requireContext(), uri)
            NowPlayingSheet.show(requireContext(), viewLifecycleOwner)
        }
    }

    private val jioMoods = listOf(
        "Trending",
        "Bollywood",
        "Punjabi",
        "Romantic",
        "Lo-Fi Chill",
        "Workout",
        "90s Retro",
        "English"
    )

    private val spMoods = listOf(
        "Trending",
        "Hot Hits Hindi",
        "Top 50 India",
        "Punjabi 101",
        "Bollywood Mush",
        "Trending Now India",
        "Indie India",
        "Global Top 50",
        "Chill Hits",
        "Mood Booster",
        "Lo-Fi Beats",
        "New Music Hindi"
    )

    private val ytMoods = listOf(
        "Trending",
        "YouTube Hits",
        "Hindi Hits",
        "Punjabi Fire",
        "Phonk & Bass",
        "Lo-Fi Beats",
        "Workout",
        "English Pop"
    )

    private data class GenreCardSpec(val title: String, val query: String, val startHex: String, val endHex: String)

    private val discoverGenres = listOf(
        GenreCardSpec("Top Hits", "Top Trending Songs 2026", "#F97316", "#B45309"),
        GenreCardSpec("Bollywood Fire", "Latest Bollywood Hits", "#EF4444", "#991B1B"),
        GenreCardSpec("Punjabi Beats", "Punjabi Hit Songs", "#A855F7", "#6B21A8"),
        GenreCardSpec("Pop & Dance", "Global Pop Dance Hits", "#10B981", "#047857"),
        GenreCardSpec("Hip-Hop", "Hindi Rap Hip Hop", "#3B82F6", "#1D4ED8"),
        GenreCardSpec("Chill Lo-Fi", "Hindi Lofi Slowed Reverb", "#14B8A6", "#0F766E"),
        GenreCardSpec("Workout", "High Energy Workout Music", "#EC4899", "#BE185D"),
        GenreCardSpec("90s Retro", "90s Bollywood Romantic", "#EAB308", "#A16207")
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMusicBinding.bind(view)
        MusicPlayerController.init(requireContext())
        MusicLibraryStore.ensureLoaded(requireContext())
        sourceFilter = when (MusicThemeManager.getActiveMusicApp(requireContext())) {
            "youtube" -> MusicSourceFilter.YOUTUBE
            "spotify" -> MusicSourceFilter.SPOTIFY
            else -> MusicSourceFilter.JIOSAAVN
        }

        applyInsets()
        applyThemeStyles()
        setupRecyclerViews()
        setupPlatformSwitcher()
        setupCategoryPills()
        setupSourcePills()
        setupChips()
        setupDiscoverGenresGrid()
        setupSearchDiscoveryChips()
        setupSearchCategoryPills()
        setupLibraryGrid()
        setupDownloadsGrid()
        setupMusicSettingsUi()
        setupSearchAndActions()
        setupConsoleAndThemeToggle()
        observePlayerState()
        observeLibraryAndDownloads()
        loadInitialFeed()
        applySectionVisibility()
        if (!MusicThemeManager.hasChosenLanguage(requireContext())) {
            view.post { if (isAdded) showLanguagePickerDialog(isFirstLaunch = true) }
        }
    }

    fun setMusicSection(section: String) {
        if (_binding != null && activeSection != section) {
            scrollYBySection[activeSection] = binding.musicScroll.scrollY
        }
        activeSection = section
        inlineDetailActive = false
        openedUserPlaylistId = ""
        openedArtist = null
        fullListMode = false
        if (_binding == null) return
        if (themeAdaptersDirty) {
            themeAdaptersDirty = false
            setupCategoryPills()
            setupSourcePills()
            setupChips()
            setupSearchDiscoveryChips()
            setupLibraryGrid()
            setupDownloadsGrid()
            if (visibleTracks.size >= 4) setupQuickDialGrid(visibleTracks)
            heroAdapter.notifyDataSetChanged()
            artistAdapter.notifyDataSetChanged()
            collectionAdapter.notifyDataSetChanged()
            videoAdapter.notifyDataSetChanged()
            trackAdapter.notifyDataSetChanged()
        }
        updateHeaderForSection()
        applySectionVisibility()
        when (activeSection) {
            "search" -> {
                setupSearchDiscoveryChips()
                val q = binding.musicSearchInput.text?.toString().orEmpty().trim()
                if (q.isNotBlank()) runSearch(q) else applySectionVisibility()
            }
            "library" -> {
                setupLibraryGrid()
                showLibraryContent()
            }
            "downloads" -> {
                setupDownloadsGrid()
                val ctx = context
                if (ctx != null && !hasAudioPermission(ctx)) {
                    val prefs = ctx.getSharedPreferences("nexplay_settings", Context.MODE_PRIVATE)
                    if (!prefs.getBoolean("asked_audio_perm", false)) {
                        prefs.edit().putBoolean("asked_audio_perm", true).apply()
                        audioPermLauncher.launch(requiredAudioPermission())
                    }
                } else if (ctx != null && cachedDeviceAudio.isEmpty()) {
                    fetchDeviceAudioTracks()
                }
                showDownloadsTracks()
            }
            "settings" -> {
                setupMusicSettingsUi()
            }
            else -> {
                refreshRecentListeningStrip()
                onMoodSelected(selectedMood)
            }
        }
        val savedY = scrollYBySection[activeSection] ?: 0
        binding.musicScroll.post {
            if (_binding != null) binding.musicScroll.scrollTo(0, savedY)
        }
    }

    fun handleBackPress(): Boolean {
        if (inlineDetailActive && activeSection == "discover" && _binding != null) {
            closeInlineDetail()
            return true
        }
        return false
    }

    private fun closeInlineDetail() {
        inlineDetailActive = false
        fullListMode = false
        openedUserPlaylistId = ""
        openedArtist = null
        binding.musicDetailSecondaryBtn.isVisible = false
        updateHeaderForSection()
        if (activeSection == "library") {
            setupLibraryGrid()
            showLibraryContent()
        } else {
            showTracks(visibleTracks)
        }
    }

    private fun openFullSongList() {
        if (visibleTracks.isEmpty()) return
        val dp = resources.displayMetrics.density
        inlineDetailActive = true
        fullListMode = true
        detailIsArtist = false
        openedUserPlaylistId = ""
        openedArtist = null
        binding.musicDetailSecondaryBtn.isVisible = false
        binding.musicDetailArtCard.radius = 16f * dp
        binding.musicDetailTag.text = "${selectedMood.uppercase()} • ENDLESS PLAYLIST"
        binding.musicDetailTitle.text = "Full Song List"
        binding.musicDetailSub.text = "${visibleTracks.size} tracks • Mini-player active"
        binding.musicTracksTitle.text = "All Songs (${visibleTracks.size})"
        val leadImg = visibleTracks.firstOrNull()?.imageUrl.orEmpty()
        binding.musicDetailArt.load(leadImg) {
            crossfade(true)
            placeholder(R.drawable.ic_music)
            error(R.drawable.ic_music)
        }
        showTracks(visibleTracks)
        binding.musicScroll.post { binding.musicScroll.smoothScrollTo(0, 0) }
    }

    private fun greetingForTimeOfDay(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (h) {
            in 5..11 -> "Good Morning"
            in 12..16 -> "Good Afternoon"
            in 17..21 -> "Good Evening"
            else -> "Late Night Vibes"
        }
    }

    private fun updateHeaderForSection() {
        val arch = MusicThemeManager.current(requireContext()).uiArchitecture
        when (activeSection) {
            "search" -> {
                binding.musicHeaderTitle.text = "Search"
                binding.musicHeaderSub.text = "JioSaavn HD, YouTube Music & Spotify Extractor"
                binding.musicSearchInput.hint = if (sourceFilter == MusicSourceFilter.SPOTIFY) {
                    "Search Spotify or paste open.spotify.com link"
                } else {
                    "Artists, Songs, Lyrics & More"
                }
            }
            "library" -> {
                binding.musicHeaderTitle.text = if (arch == "apple_music") "Library" else "Your Library"
                binding.musicHeaderSub.text = "Liked Songs, Playlists, Artists & History"
            }
            "downloads" -> {
                binding.musicHeaderTitle.text = "Downloads"
                binding.musicHeaderSub.text = "Offline Audio Vault & Device MP3"
            }
            "settings" -> {
                binding.musicHeaderTitle.text = "Music Settings"
                binding.musicHeaderSub.text = "UI Styles, Playback, Video & Storage"
            }
            else -> {
                binding.musicHeaderTitle.text = "ORVI"
                binding.musicHeaderSub.text = "320KBPS HD • DOT-MATRIX AUDIO"
                binding.musicCollectionsTitle.text = "Featured Charts & Playlists"
                binding.musicLogoWrap.background = null
                binding.musicLogoIcon.imageTintList = null
            }
        }
    }

    private fun applySectionVisibility() {
        val isDiscover = activeSection == "discover"
        val isSearch = activeSection == "search"
        val isLibrary = activeSection == "library"
        val isDownloads = activeSection == "downloads"
        val isSettings = activeSection == "settings"
        val hasQuery = !binding.musicSearchInput.text.isNullOrBlank()
        val isYtMode = sourceFilter == MusicSourceFilter.YOUTUBE
        val showDiscoverFull = isDiscover && !inlineDetailActive
        val showVideosSection = showDiscoverFull && isYtMode && homeVideos.isNotEmpty() && homeCategory != "music"

        binding.btnMusicTopSearch.isVisible = !isSearch
        binding.musicPlatformScroll.isVisible = false
        binding.musicSearchBox.isVisible = isSearch
        binding.musicSourceRow.isVisible = isSearch && hasQuery
        binding.musicSearchCatScroll.isVisible = isSearch && hasQuery
        binding.musicCategoryScroll.isVisible = showDiscoverFull && isYtMode
        binding.musicChipScroll.isVisible = showDiscoverFull
        binding.musicRecentSection.isVisible = false
        val showHero = showDiscoverFull && MusicThemeManager.isShowHeroCarousel(requireContext()) && visibleTracks.isNotEmpty() && homeCategory != "videos"
        val isNothingTheme = MusicThemeManager.current(requireContext()).isNothingMono
        binding.musicHomeConsoleCard.isVisible = showDiscoverFull && isNothingTheme
        binding.musicHeroWrap.isVisible = showHero
        binding.musicHeroDots.isVisible = showHero && heroAdapter.itemCount > 1
        binding.musicMixStrip.isVisible = showHero
        binding.musicQuickDialSection.isVisible = showDiscoverFull && MusicThemeManager.isShowQuickDial(requireContext()) && visibleTracks.size >= 4 && homeCategory != "videos"
        binding.musicInlineDetailCard.isVisible = (isDiscover || isLibrary) && inlineDetailActive
        binding.musicDiscoverWrap.isVisible = isSearch && !hasQuery
        binding.musicLibraryContainer.isVisible = isLibrary && !inlineDetailActive
        binding.musicDownloadsContainer.isVisible = isDownloads
        binding.musicSettingsContainer.isVisible = isSettings
        val searchArtistsVisible = isSearch && hasQuery && searchArtistsList.isNotEmpty()
        binding.musicArtistsTitle.text = if (searchArtistsVisible) "Artists" else "Popular Artists"
        binding.musicArtistsTitle.isVisible = (showDiscoverFull && artistAdapter.itemCount > 0 && homeCategory != "videos") || searchArtistsVisible
        binding.musicArtistsRecycler.isVisible = (showDiscoverFull && artistAdapter.itemCount > 0 && homeCategory != "videos") || searchArtistsVisible
        if (isDiscover && !inlineDetailActive && cachedArtistsList.isNotEmpty() && !searchArtistsVisible) {
            prioritizeArtistsForTaste()
        }
        binding.musicVideosTitle.isVisible = showVideosSection
        binding.musicVideosRecycler.isVisible = showVideosSection
        binding.musicCollectionsTitle.isVisible = showDiscoverFull && collectionAdapter.itemCount > 0 && homeCategory != "videos"
        binding.musicCollectionsRecycler.isVisible = showDiscoverFull && collectionAdapter.itemCount > 0 && homeCategory != "videos"

        val showEndlessShelves = showDiscoverFull && homeCategory != "videos" && !binding.musicSkeletonWrap.isVisible
        binding.musicEndlessShelvesWrap.isVisible = showEndlessShelves

        val libraryShowsTracks = isLibrary && (inlineDetailActive || libraryTab == "liked" || libraryTab == "recent")
        val showTracksArea = !isSettings && !showEndlessShelves && ((!isSearch || hasQuery) && (!isLibrary || libraryShowsTracks))
        binding.musicTracksHeader.isVisible = showTracksArea && !binding.musicSkeletonWrap.isVisible
        binding.musicTracksRecycler.isVisible = showTracksArea && !binding.musicSkeletonWrap.isVisible
        binding.musicTracksSeeAllBtn.isVisible = false
        binding.musicHomePlayPill.isVisible = false
        binding.musicHomeShufflePill.isVisible = false
        binding.musicOpenFullListCard.isVisible = false
        if (isSettings) {
            binding.musicProgress.isVisible = false
            binding.musicEmptyText.isVisible = false
            binding.musicSkeletonWrap.isVisible = false
        }
    }

    private fun applyInsets() {
        val dp = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.musicRoot) { v, insets ->
            val top = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.setPadding(
                (16 * dp).toInt(),
                top + (8 * dp).toInt(),
                (16 * dp).toInt(),
                bottom + (176 * dp).toInt()
            )
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun applyThemeStyles() {
        val ctx = requireContext()
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density

        binding.musicScroll.background = MusicThemeManager.screenBackgroundDrawable(theme)
        binding.musicHomeConsoleCard.isVisible = activeSection == "discover" && !inlineDetailActive && theme.isNothingMono
        binding.musicHomeConsoleCard.background = if (theme.isNothingMono) {
            MusicThemeManager.dotCardDrawable(theme, 20f, dp, highlighted = MusicPlayerController.state.value.isPlaying)
        } else {
            MusicThemeManager.cardDrawable(theme, 20f, dp)
        }
        binding.musicHomeDotWidget.applyTheme(theme)
        val playingTr = MusicPlayerController.state.value.currentTrack
        binding.musicHomeDotWidget.seedFromTrackKey(playingTr?.let { it.id + it.title } ?: "dotwave_nothing_dot_matrix")
        binding.musicHomeDotWidget.isPlayingActive = MusicPlayerController.state.value.isPlaying
        binding.musicConsoleTrackTitle.text = playingTr?.let { "${it.title} — ${it.artist}" } ?: "Tap any track to spin"
        binding.musicConsoleTrackTitle.setTextColor(theme.primaryTextColor)
        binding.musicConsoleStatus.text = if (MusicPlayerController.state.value.isPlaying) {
            "LIVE // ${playingTr?.sourceTag?.uppercase() ?: "320KBPS"}"
        } else {
            "ORVI // CONSOLE"
        }
        binding.musicConsoleStatus.setTextColor(Color.parseColor("#D71921"))
        binding.musicConsoleLed.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (MusicPlayerController.state.value.isPlaying) Color.parseColor("#D71921") else theme.mutedTextColor)
        }
        binding.musicConsolePrev.background = DotBorderDrawable(Color.TRANSPARENT, theme.strokeColor, 16f, dp, 1.3f, 3.0f)
        binding.musicConsolePrev.imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
        binding.musicConsoleNext.background = DotBorderDrawable(Color.TRANSPARENT, theme.strokeColor, 16f, dp, 1.3f, 3.0f)
        binding.musicConsoleNext.imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
        binding.musicConsolePlayPause.background = DotBorderDrawable(
            fillColor = if (theme.isLight) Color.parseColor("#0A0A0C") else Color.WHITE,
            dotStrokeColor = Color.parseColor("#D71921"),
            radiusDp = 18f,
            density = dp,
            dotSizeDp = 1.6f,
            dotGapDp = 3.0f
        )
        binding.musicConsolePlayPause.imageTintList = ColorStateList.valueOf(if (theme.isLight) Color.WHITE else Color.BLACK)
        binding.musicConsolePlayPause.setImageResource(
            if (MusicPlayerController.state.value.isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow_solid
        )

        binding.btnThemeToggle.text = if (theme.isLight) "○ LIGHT" else "● DARK"
        binding.btnThemeToggle.setTextColor(theme.primaryTextColor)
        binding.btnThemeToggle.background = DotBorderDrawable(
            fillColor = theme.surfaceColor,
            dotStrokeColor = if (theme.isNothingMono) Color.parseColor("#D71921") else theme.strokeColor,
            radiusDp = 16f,
            density = dp,
            dotSizeDp = 1.4f,
            dotGapDp = 3.2f
        )

        updateHeaderForSection()
        binding.btnMusicSettings.isVisible = false
        binding.musicLogoIcon.imageTintList = null
        binding.musicHeaderTitle.setTextColor(theme.primaryTextColor)
        binding.musicHeaderSub.setTextColor(theme.mutedTextColor)
        binding.musicRecentTitle.setTextColor(theme.primaryTextColor)
        binding.musicRecentSearchTitle.setTextColor(theme.primaryTextColor)
        binding.musicTrendingSearchTitle.setTextColor(theme.primaryTextColor)
        binding.musicClearSearchHistoryBtn.setTextColor(theme.accentColor)
        binding.musicDiscoverTitle.setTextColor(theme.primaryTextColor)
        binding.musicArtistsTitle.setTextColor(theme.primaryTextColor)
        binding.musicVideosTitle.setTextColor(theme.primaryTextColor)
        binding.musicCollectionsTitle.setTextColor(theme.primaryTextColor)
        binding.musicTracksTitle.setTextColor(theme.primaryTextColor)
        binding.musicStripTitle.setTextColor(theme.primaryTextColor)
        binding.musicStripSub.setTextColor(theme.accentColor)
        binding.musicQuickDialTitle.setTextColor(theme.primaryTextColor)
        binding.musicEndlessProgress.indeterminateTintList = ColorStateList.valueOf(theme.accentColor)

        binding.musicSettingsThemeTitle.setTextColor(theme.primaryTextColor)
        binding.musicSettingsThemeSub.setTextColor(theme.mutedTextColor)
        binding.musicSettingsStyleTitle.setTextColor(theme.primaryTextColor)
        binding.musicSettingsBottomTitle.setTextColor(theme.primaryTextColor)
        binding.musicSettingsSeekTitle.setTextColor(theme.primaryTextColor)
        binding.musicSettingsLyricsTitle.setTextColor(theme.primaryTextColor)
        binding.musicSettingsIconTitle.setTextColor(theme.primaryTextColor)
        binding.musicSettingsQualityTitle.setTextColor(theme.primaryTextColor)
        binding.musicSettingsVideoTitle.setTextColor(theme.primaryTextColor)

        binding.btnMusicRefresh.background = MusicThemeManager.cardDrawable(theme, 17f, dp)
        binding.btnMusicRefresh.imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
        binding.btnAudioFx.background = MusicThemeManager.cardDrawable(theme, 17f, dp)
        binding.btnAudioFx.imageTintList = ColorStateList.valueOf(theme.accentColor)
        binding.btnMusicTopSearch.background = MusicThemeManager.cardDrawable(theme, 18f, dp)
        binding.btnMusicTopSearch.imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
        binding.btnRandomMix.background = MusicThemeManager.cardDrawable(theme, 18f, dp)
        binding.btnRandomMix.imageTintList = ColorStateList.valueOf(theme.accentColor)
        binding.btnMusicAccount.background = MusicThemeManager.cardDrawable(theme, 17f, dp)
        binding.btnMusicAccount.imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
        binding.btnMusicSettings.background = MusicThemeManager.pillDrawable(
            theme.surfaceColor,
            ColorUtils.setAlphaComponent(theme.accentColor, 200),
            18f,
            dp
        )
        binding.btnMusicSettings.imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
        binding.musicSettingsSearchBox.background = MusicThemeManager.cardDrawable(theme, 22f, dp)
        binding.musicSettingsSearchIcon.imageTintList = ColorStateList.valueOf(theme.mutedTextColor)
        binding.musicSettingsSearchInput.setTextColor(theme.primaryTextColor)
        binding.musicSettingsSearchInput.setHintTextColor(theme.mutedTextColor)
        binding.musicPlayerPreviewCard.background = MusicThemeManager.cardDrawable(theme, 20f, dp)
        binding.musicPreviewTitle.setTextColor(theme.primaryTextColor)
        binding.musicPreviewSub.setTextColor(theme.mutedTextColor)
        binding.btnQuickHistory.background = MusicThemeManager.cardDrawable(theme, 17f, dp)
        binding.btnQuickHistory.imageTintList = ColorStateList.valueOf(theme.primaryTextColor)
        binding.btnQuickLiked.background = MusicThemeManager.cardDrawable(theme, 17f, dp)
        binding.btnQuickLiked.imageTintList = ColorStateList.valueOf(theme.accentColor)
        val ctaText = MusicThemeManager.ctaTextColor(theme)
        updateHeaderForSection()
        binding.musicLogoIcon.imageTintList = null
        binding.btnLocalMp3.background = MusicThemeManager.ctaDrawable(theme, 17f, dp)
        binding.btnLocalMp3.setTextColor(ctaText)

        binding.musicMixStrip.background = null
        binding.musicStripSub.setTextColor(theme.mutedTextColor)
        binding.musicStripTitle.setTextColor(theme.primaryTextColor)
        binding.musicPlayAllBtn.background = MusicThemeManager.ctaDrawable(theme, 17f, dp)
        binding.musicPlayAllBtn.setTextColor(ctaText)
        binding.musicRandomMixBtn.background = MusicThemeManager.pillDrawable(
            theme.elevatedColor,
            ColorUtils.setAlphaComponent(theme.strokeColor, 200),
            17f,
            dp
        )
        binding.musicRandomMixBtn.setTextColor(theme.primaryTextColor)

        binding.musicInlineDetailCard.background = MusicThemeManager.cardDrawable(theme, 22f, dp)
        binding.musicDetailArtCard.strokeColor = ColorUtils.setAlphaComponent(theme.accentColor, 180)
        binding.musicDetailBackBtn.background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 16f, dp)
        binding.musicDetailBackBtn.setTextColor(theme.primaryTextColor)
        binding.musicDetailShuffleBtn.background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 16f, dp)
        binding.musicDetailShuffleBtn.setTextColor(theme.primaryTextColor)
        binding.musicDetailSecondaryBtn.background = MusicThemeManager.pillDrawable(theme.elevatedColor, ColorUtils.setAlphaComponent(theme.accentColor, 140), 16f, dp)
        binding.musicDetailSecondaryBtn.setTextColor(theme.accentColor)
        binding.musicDetailPlayAllBtn.background = MusicThemeManager.ctaDrawable(theme, 16f, dp)
        binding.musicDetailPlayAllBtn.setTextColor(ctaText)
        binding.musicDetailTag.setTextColor(theme.accentColor)
        binding.musicDetailTitle.setTextColor(theme.primaryTextColor)
        binding.musicDetailSub.setTextColor(theme.mutedTextColor)

        binding.musicLibraryFilterBox.background = MusicThemeManager.cardDrawable(theme, 18f, dp)
        binding.musicLibraryFilterIcon.imageTintList = ColorStateList.valueOf(theme.mutedTextColor)
        binding.musicLibraryFilterInput.setTextColor(theme.primaryTextColor)
        binding.musicLibraryFilterInput.setHintTextColor(theme.mutedTextColor)
        binding.musicLibrarySortBtn.background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
        binding.musicLibrarySortBtn.setTextColor(theme.accentColor)

        binding.musicDlStorageCard.background = MusicThemeManager.cardDrawable(theme, 18f, dp)
        binding.musicDlStorageTitle.setTextColor(theme.primaryTextColor)
        binding.musicDlStorageSub.setTextColor(theme.mutedTextColor)
        binding.musicDlClearAllBtn.background = MusicThemeManager.pillDrawable(Color.parseColor("#2AEF4444"), Color.parseColor("#EF4444"), 14f, dp)
        binding.musicDlClearAllBtn.setTextColor(Color.parseColor("#EF4444"))
        val wifiOn = MusicThemeManager.isWifiOnlyDownloads(ctx)
        binding.musicDlWifiChip.background = if (wifiOn) {
            MusicThemeManager.ctaDrawable(theme, 14f, dp)
        } else {
            MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
        }
        binding.musicDlWifiChip.setTextColor(if (wifiOn) ctaText else theme.primaryTextColor)

        val skCol = ColorUtils.setAlphaComponent(theme.surfaceColor, if (theme.isLight) 200 else 190)
        binding.skelHero.background = MusicThemeManager.pillDrawable(skCol, theme.strokeColor, 20f, dp)
        binding.skelRow1.background = MusicThemeManager.pillDrawable(skCol, theme.strokeColor, 14f, dp)
        binding.skelRow2.background = MusicThemeManager.pillDrawable(skCol, theme.strokeColor, 14f, dp)

        binding.musicTracksSeeAllBtn.background = MusicThemeManager.pillDrawable(
            theme.elevatedColor,
            ColorUtils.setAlphaComponent(theme.accentColor, 130),
            14f,
            dp
        )
        binding.musicTracksSeeAllBtn.setTextColor(theme.accentColor)
        binding.musicHomePlayPill.background = MusicThemeManager.ctaDrawable(theme, 14f, dp)
        binding.musicHomePlayPill.setTextColor(ctaText)
        binding.musicHomeShufflePill.background = MusicThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
        binding.musicHomeShufflePill.setTextColor(theme.primaryTextColor)
        binding.musicOpenFullListCard.background = MusicThemeManager.cardDrawable(theme, 18f, dp)
        binding.musicOpenFullListTitle.setTextColor(theme.primaryTextColor)
        binding.musicOpenFullListArrow.setTextColor(theme.accentColor)

        binding.musicSearchBox.background = MusicThemeManager.cardDrawable(theme, 24f, dp)
        binding.musicSearchIcon.imageTintList = ColorStateList.valueOf(theme.mutedTextColor)
        binding.musicSearchInput.setTextColor(theme.primaryTextColor)
        binding.musicSearchInput.setHintTextColor(theme.mutedTextColor)
        binding.musicSearchClear.imageTintList = ColorStateList.valueOf(theme.mutedTextColor)
        binding.musicProgress.indeterminateTintList = ColorStateList.valueOf(theme.accentColor)
        binding.musicEmptyText.setTextColor(theme.mutedTextColor)

        binding.musicDownloadsSeg.background = MusicThemeManager.pillDrawable(theme.surfaceColor, theme.strokeColor, 22f, dp)
        binding.musicDlSegVault.background = MusicThemeManager.ctaDrawable(theme, 18f, dp)
        binding.musicDlSegVault.setTextColor(ctaText)
        binding.musicDlSegLocal.setTextColor(theme.primaryTextColor)
    }

    private var heroTracks: List<MusicTrack> = emptyList()

    private fun setupRecyclerViews() {
        heroAdapter = MusicHeroAdapter(emptyList()) { clickedTrack, pos ->
            val tracks = if (heroTracks.isNotEmpty()) heroTracks else visibleTracks
            val exactIdx = tracks.indexOfFirst { it.id == clickedTrack.id }.let { if (it >= 0) it else pos }
            if (tracks.isNotEmpty() && exactIdx in tracks.indices) {
                MusicPlayerController.playQueue(requireContext(), tracks, exactIdx)
                NowPlayingSheet.show(requireContext(), viewLifecycleOwner)
            }
        }
        binding.musicHeroPager.apply {
            adapter = heroAdapter
            offscreenPageLimit = 3
            val rv = getChildAt(0) as? RecyclerView
            rv?.clipToPadding = false
            rv?.overScrollMode = View.OVER_SCROLL_NEVER
            val peekOffsetPx = 12f * resources.displayMetrics.density
            setPageTransformer { page, position ->
                val absPos = kotlin.math.abs(position).coerceIn(0f, 1.5f)
                page.scaleY = 1f - absPos * 0.085f
                page.scaleX = 1f - absPos * 0.03f
                page.alpha = 1f - absPos * 0.2f
                page.translationX = -position * peekOffsetPx
            }
            registerOnPageChangeCallback(object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    updateHeroDots(position, heroAdapter.itemCount)
                }
            })
        }

        artistAdapter = MusicArtistAdapter(emptyList()) { artist ->
            openArtistSheet(artist)
        }
        binding.musicArtistsRecycler.apply {
            layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
            adapter = artistAdapter
        }

        collectionAdapter = MusicCollectionAdapter(emptyList()) { col ->
            openCollectionSheet(col)
        }
        binding.musicCollectionsRecycler.apply {
            layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
            adapter = collectionAdapter
        }

        videoAdapter = MusicVideoAdapter(emptyList()) { _, pos ->
            if (pos in homeVideos.indices) {
                val ctx = requireContext()
                MusicPlayerController.playQueue(ctx, homeVideos, pos)
                NowPlayingSheet.show(ctx, viewLifecycleOwner)
            }
        }
        binding.musicVideosRecycler.apply {
            layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
            adapter = videoAdapter
        }

        trackAdapter = MusicTrackAdapter(
            items = emptyList(),
            onPlayClick = { clickedTrack, pos ->
                if (activeSection == "search" && !inlineDetailActive) {
                    MusicPlayerController.playQueue(requireContext(), listOf(clickedTrack), 0)
                } else {
                    val exactIdx = visibleTracks.indexOfFirst { it.id == clickedTrack.id }.let { if (it >= 0) it else pos }
                    MusicPlayerController.playQueue(requireContext(), visibleTracks, exactIdx)
                }
                NowPlayingSheet.show(requireContext(), viewLifecycleOwner)
            },
            onLikeClick = { track ->
                MusicPlayerController.toggleLike(requireContext(), track)
            },
            onDownloadClick = { track ->
                downloadSong(track)
            },
            onDeleteClick = { track ->
                deleteOfflineSong(track)
            },
            onMoreClick = { track ->
                showTrackOptionsSheet(track)
            }
        )
        binding.musicTracksRecycler.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = trackAdapter
        }

        androidx.recyclerview.widget.ItemTouchHelper(object : androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
            0,
            androidx.recyclerview.widget.ItemTouchHelper.LEFT
        ) {
            override fun getMovementFlags(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int {
                val canSwipe = (inlineDetailActive && openedUserPlaylistId.isNotBlank()) ||
                    (activeSection == "library" && (libraryTab == "liked" || libraryTab == "recent")) ||
                    (activeSection == "downloads" && downloadsTab != "active" && downloadsTab != "failed")
                return if (canSwipe) makeMovementFlags(0, androidx.recyclerview.widget.ItemTouchHelper.LEFT) else 0
            }

            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) = false

            override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {
                val pos = vh.bindingAdapterPosition
                val tr = visibleTracks.getOrNull(pos) ?: return
                val ctx = context ?: return
                MusicHaptics.tick(vh.itemView)
                when {
                    inlineDetailActive && openedUserPlaylistId.isNotBlank() -> {
                        MusicLibraryStore.removeTrackFromPlaylist(ctx, openedUserPlaylistId, tr.id)
                        MusicLibraryStore.getPlaylists(ctx).firstOrNull { it.id == openedUserPlaylistId }?.let {
                            openUserPlaylistDetail(it)
                        }
                        Toast.makeText(ctx, "Removed '${tr.title}' from playlist", Toast.LENGTH_SHORT).show()
                    }
                    activeSection == "library" && libraryTab == "liked" -> {
                        MusicPlayerController.toggleLike(ctx, tr)
                        showLibraryContent()
                        Toast.makeText(ctx, "Removed '${tr.title}' from Liked Songs", Toast.LENGTH_SHORT).show()
                    }
                    activeSection == "library" && libraryTab == "recent" -> {
                        MusicPlayerController.removeRecentTrack(ctx, tr.id)
                        showLibraryContent()
                        Toast.makeText(ctx, "Removed '${tr.title}' from History", Toast.LENGTH_SHORT).show()
                    }
                    activeSection == "downloads" -> {
                        deleteOfflineSong(tr)
                    }
                }
            }
        }).attachToRecyclerView(binding.musicTracksRecycler)

        var pullStartY = 0f
        binding.musicScroll.setOnTouchListener { _, ev ->
            if (activeSection == "discover" && !inlineDetailActive && binding.musicScroll.scrollY == 0) {
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> pullStartY = ev.rawY
                    android.view.MotionEvent.ACTION_UP -> {
                        if (pullStartY > 0f && ev.rawY - pullStartY > 220f) {
                            pullStartY = 0f
                            refreshMusicHome()
                        }
                        pullStartY = 0f
                    }
                    android.view.MotionEvent.ACTION_CANCEL -> pullStartY = 0f
                }
            } else {
                pullStartY = 0f
            }
            false
        }

        binding.musicScroll.setOnScrollChangeListener { v: androidx.core.widget.NestedScrollView, _, scrollY, _, oldScrollY ->
            if (scrollY > oldScrollY && activeSection == "discover") {
                val child = v.getChildAt(0) ?: return@setOnScrollChangeListener
                val diff = child.bottom - (v.height + scrollY)
                if (diff <= (360 * resources.displayMetrics.density).toInt()) {
                    if (inlineDetailActive && fullListMode) {
                        loadNextEndlessBatch()
                    } else if (!inlineDetailActive && homeCategory != "videos") {
                        loadNextEndlessHomeShelf()
                    }
                }
            }
        }
    }

    private fun refreshMusicHome() {
        MusicRepository.clearTransientCaches()
        binding.btnMusicRefresh.animate().rotationBy(360f).setDuration(420L).start()
        loadInitialFeed(forceRefresh = true)
    }

    private fun setupPlatformSwitcher() {
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicPlatformRow.removeAllViews()

        val specs = listOf(
            Triple(MusicSourceFilter.JIOSAAVN, "JioSaavn", "320k HD" to Color.parseColor("#2BC5B4")),
            Triple(MusicSourceFilter.YOUTUBE, "YouTube", "Audio+Vid" to Color.parseColor("#FF0033")),
            Triple(MusicSourceFilter.SPOTIFY, "Spotify", "Extractor" to Color.parseColor("#1ED760"))
        )

        specs.forEachIndexed { idx, (filter, label, meta) ->
            val (subText, brandCol) = meta
            val on = sourceFilter == filter
            val pill = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((9 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
                background = if (on) {
                    if (theme.isNothingMono) {
                        MusicThemeManager.dotCardDrawable(theme, 16f, dp, highlighted = true)
                    } else {
                        MusicThemeManager.pillDrawable(
                            ColorUtils.setAlphaComponent(brandCol, if (theme.isLight) 42 else 58),
                            brandCol,
                            15f,
                            dp
                        )
                    }
                } else {
                    if (theme.isNothingMono) {
                        DotBorderDrawable(theme.surfaceColor, theme.strokeColor, 16f, dp, 1.3f, 3.2f)
                    } else {
                        MusicThemeManager.pillDrawable(theme.surfaceColor, theme.strokeColor, 15f, dp)
                    }
                }
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply { if (idx < specs.lastIndex) marginEnd = (6 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.confirm(it)
                    val appKey = when (filter) {
                        MusicSourceFilter.YOUTUBE -> "youtube"
                        MusicSourceFilter.SPOTIFY -> "spotify"
                        else -> "jiosaavn"
                    }
                    MusicThemeManager.setActiveMusicApp(ctx, appKey)
                    sourceFilter = filter
                    selectedMood = "Trending"
                    homeCategory = "all"
                    endlessPage = 0
                    inlineDetailActive = false
                    setupPlatformSwitcher()
                    setupCategoryPills()
                    setupChips()
                    setupSourcePills()
                    updateHeaderForSection()
                    refreshCollectionCardsForPlatform()
                    val q = binding.musicSearchInput.text?.toString().orEmpty().trim()
                    if (activeSection == "search" && q.isNotBlank()) {
                        runSearch(q)
                    } else {
                        onMoodSelected("Trending")
                    }
                    applySectionVisibility()
                }
            }
            val activeDotCol = if (theme.isNothingMono && on) Color.parseColor("#D71921") else brandCol
            val dot = View(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (on || !theme.isNothingMono) activeDotCol else theme.mutedTextColor)
                }
                layoutParams = LinearLayout.LayoutParams((8 * dp).toInt(), (8 * dp).toInt()).apply {
                    marginEnd = (6 * dp).toInt()
                }
            }
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(ctx).apply {
                text = label
                textSize = 12f
                maxLines = 1
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (on) theme.primaryTextColor else theme.mutedTextColor)
            })
            col.addView(TextView(ctx).apply {
                text = subText
                textSize = 9.5f
                maxLines = 1
                setTextColor(if (on) brandCol else theme.mutedTextColor)
            })
            pill.addView(dot)
            pill.addView(col)
            binding.musicPlatformRow.addView(pill)
        }
    }

    private fun prioritizeArtistsForTaste() {
        val ctx = context ?: return
        if (cachedArtistsList.isEmpty()) return
        val taste = MusicRepository.analyzeListeningTaste(
            MusicPlayerController.getRecentTracks(ctx),
            MusicPlayerController.getLikedTracks(ctx)
        )
        if (taste == null || taste.topArtists.isEmpty()) {
            artistAdapter.update(cachedArtistsList)
            return
        }
        val favored = cachedArtistsList.filter { a ->
            taste.topArtists.any { fav -> a.name.contains(fav, true) || fav.contains(a.name, true) }
        }
        val rest = cachedArtistsList.filterNot { it in favored }
        artistAdapter.update(favored + rest)
    }

    private fun applyPersonalizedTasteBoost(showImmediately: Boolean) {
        val ctx = context ?: return
        val feed = homeFeed ?: return
        val recent = MusicPlayerController.getRecentTracks(ctx)
        val liked = MusicPlayerController.getLikedTracks(ctx)
        if (recent.isEmpty() && liked.isEmpty()) return
        val targetMood = selectedMood
        val targetFilter = sourceFilter
        if (showImmediately) binding.musicProgress.isVisible = true
        val base = when (targetFilter) {
            MusicSourceFilter.SPOTIFY -> feed.spotifyTracks
            MusicSourceFilter.YOUTUBE -> visibleTracks
            else -> feed.trendingTracks
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val mixed = MusicRepository.fetchPersonalizedMix(
                recent = recent,
                liked = liked,
                baseTracks = base,
                filter = targetFilter,
                limit = 24
            )
            if (_binding != null &&
                activeSection == "discover" &&
                !inlineDetailActive &&
                selectedMood == targetMood &&
                sourceFilter == targetFilter &&
                homeCategory != "videos" &&
                mixed.isNotEmpty()
            ) {
                binding.musicProgress.isVisible = false
                showTracks(mixed)
            }
        }
    }

    private fun refreshCollectionCardsForPlatform() {
        val feed = homeFeed ?: return
        val cards = when (sourceFilter) {
            MusicSourceFilter.JIOSAAVN -> (feed.charts + feed.playlists.filterNot { it.type == "editorial" } + feed.newAlbums.filterNot { it.type == "apple_album" })
                .distinctBy { it.id }.take(24)
            MusicSourceFilter.YOUTUBE -> (feed.youtubePlaylists + feed.curatedPlaylists)
                .distinctBy { it.id }.take(24)
            MusicSourceFilter.APPLE_MUSIC -> (feed.curatedPlaylists.filter { it.id.startsWith("ed_top") || it.id.startsWith("ed_global") } + feed.appleAlbums)
                .distinctBy { it.id }.take(24)
            MusicSourceFilter.SPOTIFY -> (feed.spotifyPlaylists + feed.curatedPlaylists)
                .distinctBy { it.id }.take(24)
            MusicSourceFilter.AMAZON -> (feed.appleAlbums + feed.charts + feed.curatedPlaylists)
                .distinctBy { it.id }.take(24)
            MusicSourceFilter.AUDIUS -> (feed.curatedPlaylists.filter { it.id == "ed_audius_hot" } + feed.playlists)
                .distinctBy { it.id }.take(12)
            else -> (feed.curatedPlaylists + feed.appleAlbums + feed.charts + feed.playlists + feed.newAlbums)
                .distinctBy { it.id }.take(24)
        }
        collectionAdapter.update(cards)
    }

    private fun setupCategoryPills() {
        val ctx = requireContext()
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicCategoryRow.removeAllViews()
        listOf("all" to "All", "music" to "Music", "videos" to "Music Videos").forEach { (id, label) ->
            val on = homeCategory == id
            val tv = TextView(ctx).apply {
                text = label
                textSize = 12f
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(theme) else theme.primaryTextColor)
                setPadding((14 * dp).toInt(), (7 * dp).toInt(), (14 * dp).toInt(), (7 * dp).toInt())
                background = if (on) MusicThemeManager.ctaDrawable(theme, 18f, dp)
                else MusicThemeManager.pillDrawable(theme.surfaceColor, theme.strokeColor, 18f, dp)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    homeCategory = id
                    setupCategoryPills()
                    if (id == "videos" && homeVideos.isNotEmpty()) {
                        showTracks(homeVideos)
                    } else {
                        onMoodSelected(selectedMood)
                    }
                    applySectionVisibility()
                }
            }
            binding.musicCategoryRow.addView(tv)
        }
    }

    private fun refreshRecentListeningStrip() {
        if (_binding == null) return
        val ctx = context ?: return
        val recent = MusicPlayerController.getRecentTracks(ctx).take(12)
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicRecentRow.removeAllViews()
        recent.forEachIndexed { idx, tr ->
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = MusicThemeManager.cardDrawable(theme, 14f, dp)
                setPadding((8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams((114 * dp).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = (10 * dp).toInt()
                }
                setOnClickListener { v ->
                    MusicHaptics.tick(v)
                    MusicPlayerController.playQueue(ctx, recent, idx)
                    NowPlayingSheet.show(ctx, viewLifecycleOwner)
                }
            }
            val artCard = com.google.android.material.card.MaterialCardView(ctx).apply {
                radius = 10f * dp
                cardElevation = 0f
                strokeWidth = 0
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (96 * dp).toInt())
            }
            val iv = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                load(tr.imageUrl) {
                    crossfade(true)
                    placeholder(R.drawable.ic_music)
                    error(R.drawable.ic_music)
                }
            }
            artCard.addView(iv, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
            card.addView(artCard)
            card.addView(TextView(ctx).apply {
                text = tr.title
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.primaryTextColor)
                setPadding(0, (7 * dp).toInt(), 0, 0)
            })
            card.addView(TextView(ctx).apply {
                text = tr.artist
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                textSize = 10.5f
                setTextColor(theme.mutedTextColor)
            })
            binding.musicRecentRow.addView(card)
        }
        applySectionVisibility()
    }

    private fun setupSearchDiscoveryChips() {
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        MusicLibraryStore.ensureLoaded(ctx)

        val history = MusicLibraryStore.searchHistory.value
        binding.musicRecentSearchChips.removeAllViews()
        binding.musicSearchHistorySection.isVisible = history.isNotEmpty()
        history.forEach { q ->
            val chip = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = MusicThemeManager.pillDrawable(theme.surfaceColor, theme.strokeColor, 16f, dp)
                setPadding((12 * dp).toInt(), (7 * dp).toInt(), (8 * dp).toInt(), (7 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * dp).toInt() }
            }
            val tv = TextView(ctx).apply {
                text = q
                textSize = 12f
                setTextColor(theme.primaryTextColor)
                setOnClickListener {
                    binding.musicSearchInput.setText(q)
                    binding.musicSearchInput.setSelection(q.length)
                    runSearch(q)
                }
            }
            val del = TextView(ctx).apply {
                text = " ×"
                textSize = 14f
                setTextColor(theme.mutedTextColor)
                setPadding((6 * dp).toInt(), 0, (4 * dp).toInt(), 0)
                setOnClickListener {
                    MusicLibraryStore.removeSearchQuery(ctx, q)
                    setupSearchDiscoveryChips()
                }
            }
            chip.addView(tv)
            chip.addView(del)
            binding.musicRecentSearchChips.addView(chip)
        }

        binding.musicTrendingSearchChips.removeAllViews()
        listOf("Arijit Singh", "Diljit Dosanjh", "Hindi LoFi", "Karan Aujla", "90s Romantic", "Global Top 2026").forEach { tr ->
            val tv = TextView(ctx).apply {
                text = tr
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.accentColor)
                background = MusicThemeManager.pillDrawable(
                    ColorUtils.setAlphaComponent(theme.accentColor, 26),
                    ColorUtils.setAlphaComponent(theme.accentColor, 110),
                    16f, dp
                )
                setPadding((13 * dp).toInt(), (7 * dp).toInt(), (13 * dp).toInt(), (7 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    binding.musicSearchInput.setText(tr)
                    binding.musicSearchInput.setSelection(tr.length)
                    runSearch(tr)
                }
            }
            binding.musicTrendingSearchChips.addView(tv)
        }
    }

    private fun setupSearchCategoryPills() {
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicSearchCatRow.removeAllViews()
        listOf("all" to "All", "songs" to "Songs", "videos" to "Music Videos", "artists" to "Artists").forEach { (id, label) ->
            val on = searchCategory == id
            val tv = TextView(ctx).apply {
                text = label
                textSize = 12f
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(theme) else theme.primaryTextColor)
                background = if (on) MusicThemeManager.ctaDrawable(theme, 16f, dp)
                else MusicThemeManager.pillDrawable(theme.surfaceColor, theme.strokeColor, 16f, dp)
                setPadding((13 * dp).toInt(), (6 * dp).toInt(), (13 * dp).toInt(), (6 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    searchCategory = id
                    setupSearchCategoryPills()
                    val q = binding.musicSearchInput.text?.toString().orEmpty().trim()
                    if (q.isNotBlank()) runSearch(q)
                }
            }
            binding.musicSearchCatRow.addView(tv)
        }
    }

    private fun setupSourcePills() {
        val ctx = requireContext()
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicSourceRow.removeAllViews()

        listOf(MusicSourceFilter.JIOSAAVN, MusicSourceFilter.YOUTUBE, MusicSourceFilter.SPOTIFY).forEach { sf ->
            val active = sf == sourceFilter
            val tv = TextView(ctx).apply {
                text = sf.label
                textSize = 11.5f
                setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (active) MusicThemeManager.ctaTextColor(theme) else theme.mutedTextColor)
                setPadding((14 * dp).toInt(), (6 * dp).toInt(), (14 * dp).toInt(), (6 * dp).toInt())
                background = if (active) {
                    MusicThemeManager.ctaDrawable(theme, 16f, dp)
                } else {
                    MusicThemeManager.pillDrawable(theme.surfaceColor, theme.strokeColor, 16f, dp)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    sourceFilter = sf
                    setupSourcePills()
                    val q = binding.musicSearchInput.text?.toString().orEmpty().trim()
                    if (q.isNotBlank()) runSearch(q) else onMoodSelected(selectedMood)
                }
            }
            binding.musicSourceRow.addView(tv)
        }
    }

    private fun setupDiscoverGenresGrid() {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        binding.musicDiscoverGrid.removeAllViews()

        val artPool = (homeFeed?.appleChartsTracks.orEmpty() +
            homeFeed?.trendingTracks.orEmpty() +
            homeFeed?.spotifyTracks.orEmpty())
            .mapNotNull { it.imageUrl.takeIf { u -> u.isNotBlank() } }
            .distinct()

        discoverGenres.chunked(2).forEachIndexed { rowIdx, pair ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * dp).toInt() }
            }
            pair.forEachIndexed { idx, spec ->
                val cardWrap = com.google.android.material.card.MaterialCardView(ctx).apply {
                    radius = 18f * dp
                    cardElevation = 0f
                    strokeWidth = (1f * dp).toInt().coerceAtLeast(1)
                    strokeColor = Color.parseColor("#24FFFFFF")
                    layoutParams = LinearLayout.LayoutParams(0, (88 * dp).toInt(), 1f).apply {
                        if (idx == 0) marginEnd = (10 * dp).toInt()
                    }
                    setOnClickListener {
                        MusicHaptics.tick(it)
                        binding.musicSearchInput.setText(spec.query)
                        runSearch(spec.query, updateTitle = spec.title)
                    }
                }
                val innerFrame = android.widget.FrameLayout(ctx)
                val bgImg = ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    alpha = 0.65f
                    val imgUrl = artPool.getOrNull((rowIdx * 2 + idx) % maxOf(1, artPool.size)).orEmpty()
                    if (imgUrl.isNotBlank()) {
                        load(imgUrl) { crossfade(true) }
                    }
                }
                val gradOverlay = View(ctx).apply {
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(
                            ColorUtils.setAlphaComponent(Color.parseColor(spec.startHex), 210),
                            ColorUtils.setAlphaComponent(Color.parseColor(spec.endHex), 225)
                        )
                    )
                }
                val title = TextView(ctx).apply {
                    text = spec.title
                    setTextColor(Color.WHITE)
                    textSize = 15.5f
                    setTypeface(null, Typeface.BOLD)
                    layoutParams = android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM or Gravity.START
                    ).apply {
                        setMargins((14 * dp).toInt(), 0, (12 * dp).toInt(), (12 * dp).toInt())
                    }
                }
                innerFrame.addView(bgImg)
                innerFrame.addView(gradOverlay)
                innerFrame.addView(title)
                cardWrap.addView(innerFrame)
                row.addView(cardWrap)
            }
            binding.musicDiscoverGrid.addView(row)
        }
    }

    private fun setupLibraryGrid() {
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicLibraryGrid.removeAllViews()

        val likedCount = MusicPlayerController.getLikedTracks(ctx).size
        val plCount = MusicLibraryStore.getPlaylists(ctx).size
        val artCount = MusicLibraryStore.followedArtists.value.size
        val stats = MusicLibraryStore.getListeningStats(ctx)
        val recCount = MusicPlayerController.getRecentTracks(ctx).size

        data class LibTile(val id: String, val label: String, val count: String, val iconRes: Int, val onClick: () -> Unit)
        val tiles = listOf(
            LibTile("liked", "Liked", "$likedCount songs", R.drawable.ic_heart) {
                libraryTab = "liked"; setupLibraryGrid(); showLibraryContent()
            },
            LibTile("downloads", "Downloaded", "Offline vault", R.drawable.ic_dl_arrow) {
                (activity as? MainActivity)?.switchToMusicMode("downloads")
            },
            LibTile("playlists", "Playlists", "$plCount lists", R.drawable.ic_queue_music) {
                libraryTab = "playlists"; setupLibraryGrid(); showLibraryContent()
            },
            LibTile("artists", "Artists", "$artCount saved", R.drawable.ic_nexplay_music) {
                libraryTab = "artists"; setupLibraryGrid(); showLibraryContent()
            },
            LibTile("recent", "History", "$recCount played", R.drawable.ic_history) {
                libraryTab = "recent"; setupLibraryGrid(); showLibraryContent()
            },
            LibTile("new_pl", "New List", "Create mix", R.drawable.ic_music) {
                showCreatePlaylistDialog()
            },
            LibTile("local", "Local MP3", "Device audio", R.drawable.ic_p_audio) {
                localAudioPicker.launch(arrayOf("audio/*"))
            },
            LibTile("stats", "Stats Recap", "${stats.totalPlays} plays", R.drawable.ic_music) {
                DotWaveDialogs.showListeningStatsDialog(ctx)
            }
        )

        tiles.chunked(2).forEach { pair ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (9 * dp).toInt() }
            }
            pair.forEachIndexed { idx, tile ->
                val active = tile.id == libraryTab
                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((14 * dp).toInt(), (12 * dp).toInt(), (12 * dp).toInt(), (12 * dp).toInt())
                    background = if (active) MusicThemeManager.ctaDrawable(theme, 24f, dp)
                    else MusicThemeManager.pillDrawable(
                        ColorUtils.setAlphaComponent(theme.surfaceColor, if (theme.isLight) 235 else 210),
                        theme.strokeColor,
                        24f,
                        dp
                    )
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx == 0) marginEnd = (10 * dp).toInt()
                    }
                    setOnClickListener { MusicHaptics.tick(it); tile.onClick() }
                }
                val icon = ImageView(ctx).apply {
                    setImageResource(tile.iconRes)
                    imageTintList = ColorStateList.valueOf(if (active) MusicThemeManager.ctaTextColor(theme) else theme.accentColor)
                    layoutParams = LinearLayout.LayoutParams((18 * dp).toInt(), (18 * dp).toInt()).apply {
                        marginEnd = (10 * dp).toInt()
                    }
                }
                val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(ctx).apply {
                    text = tile.label
                    textSize = 13f
                    maxLines = 1
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (active) MusicThemeManager.ctaTextColor(theme) else theme.primaryTextColor)
                })
                col.addView(TextView(ctx).apply {
                    text = tile.count
                    textSize = 10.5f
                    setTextColor(if (active) ColorUtils.setAlphaComponent(MusicThemeManager.ctaTextColor(theme), 205) else theme.mutedTextColor)
                })
                card.addView(icon)
                card.addView(col)
                row.addView(card)
            }
            binding.musicLibraryGrid.addView(row)
        }
    }

    private fun showLibraryContent() {
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicLibraryCardsWrap.removeAllViews()
        val filterQ = binding.musicLibraryFilterInput.text?.toString().orEmpty().trim()
        binding.musicLibraryFilterBox.isVisible = !inlineDetailActive
        binding.musicLibrarySortBtn.text = when (librarySortMode) {
            "title" -> "Sort: A-Z"
            "duration" -> "Sort: Duration"
            else -> "Sort: Recent"
        }

        when (libraryTab) {
            "playlists" -> {
                binding.musicLibraryCardsWrap.isVisible = true
                var playlists = MusicLibraryStore.getPlaylists(ctx)
                if (filterQ.isNotBlank()) playlists = playlists.filter { it.name.contains(filterQ, true) }
                if (playlists.isEmpty()) {
                    binding.musicEmptyText.isVisible = true
                    binding.musicEmptyText.text = "No playlists yet. Tap '+ New Playlist' to create one."
                } else {
                    binding.musicEmptyText.isVisible = false
                    playlists.forEach { pl ->
                        val card = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            background = MusicThemeManager.cardDrawable(theme, 18f, dp)
                            setPadding((14 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = (10 * dp).toInt() }
                            setOnClickListener {
                                MusicHaptics.tick(it)
                                openUserPlaylistDetail(pl)
                            }
                        }
                        val col = LinearLayout(ctx).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        col.addView(TextView(ctx).apply {
                            text = pl.name
                            textSize = 14.5f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(theme.primaryTextColor)
                        })
                        col.addView(TextView(ctx).apply {
                            text = "${pl.tracks.size} songs"
                            textSize = 11.5f
                            setTextColor(theme.mutedTextColor)
                        })
                        val playBtn = TextView(ctx).apply {
                            text = "Play"
                            textSize = 11.5f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(MusicThemeManager.ctaTextColor(theme))
                            background = MusicThemeManager.ctaDrawable(theme, 14f, dp)
                            setPadding((12 * dp).toInt(), (6 * dp).toInt(), (12 * dp).toInt(), (6 * dp).toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { marginEnd = (6 * dp).toInt() }
                            setOnClickListener {
                                MusicHaptics.tick(it)
                                if (pl.tracks.isNotEmpty()) {
                                    MusicPlayerController.playQueue(ctx, pl.tracks, 0)
                                    NowPlayingSheet.show(ctx, viewLifecycleOwner)
                                } else openUserPlaylistDetail(pl)
                            }
                        }
                        val renameBtn = TextView(ctx).apply {
                            text = "Edit"
                            textSize = 11.5f
                            setTextColor(theme.accentColor)
                            setPadding((8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt())
                            setOnClickListener { showRenameOrDeletePlaylistDialog(pl) }
                        }
                        card.addView(col)
                        card.addView(playBtn)
                        card.addView(renameBtn)
                        binding.musicLibraryCardsWrap.addView(card)
                    }
                }
            }
            "artists" -> {
                binding.musicLibraryCardsWrap.isVisible = true
                var artists = MusicLibraryStore.followedArtists.value
                if (filterQ.isNotBlank()) artists = artists.filter { it.name.contains(filterQ, true) }
                if (artists.isEmpty()) {
                    binding.musicEmptyText.isVisible = true
                    binding.musicEmptyText.text = "Follow artists from any artist page to see them here."
                } else {
                    binding.musicEmptyText.isVisible = false
                    artists.forEach { art ->
                        val card = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            background = MusicThemeManager.cardDrawable(theme, 18f, dp)
                            setPadding((12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = (10 * dp).toInt() }
                            setOnClickListener { openArtistSheet(art) }
                        }
                        val imgCard = com.google.android.material.card.MaterialCardView(ctx).apply {
                            radius = 22f * dp; cardElevation = 0f; strokeWidth = 0
                            layoutParams = LinearLayout.LayoutParams((44 * dp).toInt(), (44 * dp).toInt()).apply { marginEnd = (12 * dp).toInt() }
                        }
                        imgCard.addView(ImageView(ctx).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            load(art.imageUrl) { placeholder(R.drawable.ic_nexplay_music); error(R.drawable.ic_nexplay_music) }
                        }, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
                        card.addView(imgCard)
                        card.addView(TextView(ctx).apply {
                            text = art.name; textSize = 14f; setTypeface(null, Typeface.BOLD)
                            setTextColor(theme.primaryTextColor)
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        card.addView(TextView(ctx).apply {
                            text = "Following"; textSize = 11.5f; setTypeface(null, Typeface.BOLD)
                            setTextColor(theme.accentColor)
                            background = MusicThemeManager.pillDrawable(theme.elevatedColor, ColorUtils.setAlphaComponent(theme.accentColor, 130), 14f, dp)
                            setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
                            setOnClickListener {
                                MusicLibraryStore.toggleFollowArtist(ctx, art)
                                setupLibraryGrid()
                                showLibraryContent()
                            }
                        })
                        binding.musicLibraryCardsWrap.addView(card)
                    }
                }
            }
            "recent" -> {
                binding.musicLibraryCardsWrap.isVisible = false
                binding.musicTracksTitle.text = "Listening History"
                baseLibraryTracks = MusicPlayerController.getRecentTracks(ctx)
                showTracks(applyLibraryFilterAndSort(baseLibraryTracks))
            }
            else -> {
                binding.musicLibraryCardsWrap.isVisible = false
                binding.musicTracksTitle.text = "Liked Songs"
                baseLibraryTracks = MusicPlayerController.getLikedTracks(ctx)
                showTracks(applyLibraryFilterAndSort(baseLibraryTracks))
            }
        }
        applySectionVisibility()
    }

    private fun applyLibraryFilterAndSort(list: List<MusicTrack>): List<MusicTrack> {
        val q = binding.musicLibraryFilterInput.text?.toString().orEmpty().trim()
        val filtered = if (q.isBlank()) list else list.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
        }
        return when (librarySortMode) {
            "title" -> filtered.sortedBy { it.title.lowercase() }
            "duration" -> filtered.sortedByDescending { it.durationSec }
            else -> filtered
        }
    }

    private fun openUserPlaylistDetail(pl: MusicUserPlaylist) {
        val dp = resources.displayMetrics.density
        inlineDetailActive = true
        detailIsArtist = false
        openedArtist = null
        openedUserPlaylistId = pl.id
        binding.musicDetailArtCard.radius = 16f * dp
        binding.musicDetailTag.text = "YOUR PLAYLIST"
        binding.musicDetailTitle.text = pl.name
        binding.musicDetailSub.text = "${pl.tracks.size} tracks • Tap ⋮ on a song to remove or add"
        binding.musicTracksTitle.text = pl.name
        binding.musicDetailSecondaryBtn.isVisible = true
        binding.musicDetailSecondaryBtn.text = "Manage"
        val art = pl.tracks.firstOrNull()?.imageUrl.orEmpty()
        binding.musicDetailArt.load(art) { crossfade(true); placeholder(R.drawable.ic_music); error(R.drawable.ic_music) }
        showTracks(pl.tracks)
        binding.musicScroll.post { binding.musicScroll.smoothScrollTo(0, 0) }
    }

    private fun showCreatePlaylistDialog(seedTrack: MusicTrack? = null) {
        val ctx = context ?: return
        DotWaveDialogs.showTextInputDialog(
            ctx = ctx,
            title = "Create Playlist",
            subtitle = if (seedTrack != null) "Adding '${seedTrack.title}'" else "Build your custom music mix",
            hint = "Playlist name (e.g. Late Night Drive)",
            positiveLabel = "Create"
        ) { name ->
            val created = MusicLibraryStore.createPlaylist(ctx, name, seedTrack)
            Toast.makeText(ctx, "Playlist '${created.name}' created", Toast.LENGTH_SHORT).show()
            if (activeSection == "library") {
                setupLibraryGrid()
                showLibraryContent()
            }
        }
    }

    private fun showRenameOrDeletePlaylistDialog(pl: MusicUserPlaylist) {
        val ctx = context ?: return
        DotWaveDialogs.showSingleChoiceDialog(
            ctx = ctx,
            title = pl.name,
            subtitle = "${pl.tracks.size} songs in playlist",
            options = listOf(
                DotWaveDialogs.ChoiceOption("rename", "Rename Playlist", "Change the playlist title"),
                DotWaveDialogs.ChoiceOption("delete", "Delete Playlist", "Remove playlist (songs stay in Library)")
            ),
            selectedId = ""
        ) { opt ->
            if (opt.id == "rename") {
                DotWaveDialogs.showTextInputDialog(
                    ctx = ctx,
                    title = "Rename Playlist",
                    hint = "Enter new playlist name",
                    initialValue = pl.name,
                    positiveLabel = "Rename"
                ) { newName ->
                    MusicLibraryStore.renamePlaylist(ctx, pl.id, newName)
                    if (openedUserPlaylistId == pl.id) binding.musicDetailTitle.text = newName
                    setupLibraryGrid()
                    showLibraryContent()
                }
            } else if (opt.id == "delete") {
                DotWaveDialogs.showConfirmDialog(
                    ctx = ctx,
                    title = "Delete '${pl.name}'?",
                    message = "This will delete the playlist. Your liked and downloaded songs stay safe.",
                    confirmLabel = "Delete",
                    isDestructive = true
                ) {
                    MusicLibraryStore.deletePlaylist(ctx, pl.id)
                    openedUserPlaylistId = ""
                    inlineDetailActive = false
                    setupLibraryGrid()
                    showLibraryContent()
                }
            }
        }
    }

    private fun showAddToPlaylistDialog(track: MusicTrack) {
        val ctx = context ?: return
        val pls = MusicLibraryStore.getPlaylists(ctx)
        val opts = pls.map {
            DotWaveDialogs.ChoiceOption(it.id, it.name, "${it.tracks.size} songs")
        } + DotWaveDialogs.ChoiceOption("__new__", "+ Create New Playlist", "Start a fresh playlist with this track")
        DotWaveDialogs.showSingleChoiceDialog(
            ctx = ctx,
            title = "Add to Playlist",
            subtitle = track.title,
            options = opts,
            selectedId = ""
        ) { chosen ->
            if (chosen.id == "__new__") {
                showCreatePlaylistDialog(seedTrack = track)
            } else {
                val added = MusicLibraryStore.addTrackToPlaylist(ctx, chosen.id, track)
                Toast.makeText(
                    ctx,
                    if (added) "Added to '${chosen.title}'" else "Already in '${chosen.title}'",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun showTrackOptionsSheet(track: MusicTrack) {
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        val dialog = BottomSheetDialog(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val r = 24f * dp
            background = GradientDrawable().apply {
                setColor(MusicThemeManager.modalColor(theme))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setStroke((1f * dp).toInt().coerceAtLeast(1), theme.strokeColor)
            }
            setPadding((20 * dp).toInt(), (18 * dp).toInt(), (20 * dp).toInt(), (26 * dp).toInt())
        }
        root.addView(TextView(ctx).apply {
            text = track.title
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        root.addView(TextView(ctx).apply {
            text = track.artist
            textSize = 12.5f
            setTextColor(theme.mutedTextColor)
            setPadding(0, (2 * dp).toInt(), 0, (12 * dp).toInt())
        })

        val opts = mutableListOf<Pair<String, () -> Unit>>(
            "Play Next" to { MusicPlayerController.enqueueNext(ctx, track) },
            "Add to Queue" to { MusicPlayerController.addToQueue(ctx, track) },
            "Add to Playlist" to { showAddToPlaylistDialog(track) },
            (if (MusicPlayerController.isLiked(track.id)) "Remove from Liked Songs" else "Save to Liked Songs") to {
                MusicPlayerController.toggleLike(ctx, track)
            },
            "Download Offline" to { downloadSong(track) },
            "Go to Artist (${track.artist.substringBefore(",")})" to {
                val artName = track.artist.substringBefore(",").trim().ifBlank { track.artist }
                openArtistSheet(MusicArtist(artName, artName, track.imageUrl))
            },
            "Song Details & Info" to {
                DotWaveDialogs.showSongDetailsDialog(ctx, track, track.youtubeUrl.isNotBlank())
            }
        )
        if (openedUserPlaylistId.isNotBlank()) {
            val plId = openedUserPlaylistId
            opts.add("Remove from This Playlist" to {
                MusicLibraryStore.removeTrackFromPlaylist(ctx, plId, track.id)
                val updated = MusicLibraryStore.getPlaylists(ctx).firstOrNull { it.id == plId }
                if (updated != null) openUserPlaylistDetail(updated)
            })
        }

        opts.forEach { (label, act) ->
            root.addView(TextView(ctx).apply {
                text = label
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.primaryTextColor)
                background = MusicThemeManager.cardDrawable(theme, 14f, dp)
                setPadding((14 * dp).toInt(), (13 * dp).toInt(), (14 * dp).toInt(), (13 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    dialog.dismiss()
                    act()
                }
            })
        }
        dialog.setContentView(root)
        dialog.show()
    }

    private fun observeLibraryAndDownloads() {
        viewLifecycleOwner.lifecycleScope.launch {
            OfflineDownloadManager.itemsFlow.collectLatest {
                if (_binding != null && activeSection == "downloads") {
                    showDownloadsTracks()
                }
            }
        }
    }

    private fun setupDownloadsGrid() {
        val ctx = requireContext()
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicDownloadsGrid.removeAllViews()

        data class DlTile(val id: String, val label: String, val iconRes: Int, val onClick: () -> Unit)
        val tiles = listOf(
            DlTile("all", "All Offline", R.drawable.ic_dl_arrow) {
                downloadsTab = "all"; setupDownloadsGrid(); showDownloadsTracks()
            },
            DlTile("active", "Downloading", R.drawable.ic_refresh) {
                downloadsTab = "active"; setupDownloadsGrid(); showDownloadsTracks()
            },
            DlTile("completed", "Completed", R.drawable.ic_music) {
                downloadsTab = "completed"; setupDownloadsGrid(); showDownloadsTracks()
            },
            DlTile("failed", "Failed", R.drawable.ic_close) {
                downloadsTab = "failed"; setupDownloadsGrid(); showDownloadsTracks()
            }
        )

        tiles.chunked(2).forEach { pair ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * dp).toInt() }
            }
            pair.forEachIndexed { idx, tile ->
                val active = tile.id == downloadsTab
                val pill = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
                    background = if (active) {
                        MusicThemeManager.ctaDrawable(theme, 18f, dp)
                    } else {
                        MusicThemeManager.cardDrawable(theme, 18f, dp)
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx == 0) marginEnd = (10 * dp).toInt()
                    }
                    setOnClickListener { tile.onClick() }
                }
                val activeTint = MusicThemeManager.ctaTextColor(theme)
                val icon = ImageView(ctx).apply {
                    setImageResource(tile.iconRes)
                    imageTintList = ColorStateList.valueOf(if (active) activeTint else theme.accentColor)
                    layoutParams = LinearLayout.LayoutParams((17 * dp).toInt(), (17 * dp).toInt()).apply {
                        marginEnd = (10 * dp).toInt()
                    }
                }
                val tv = TextView(ctx).apply {
                    text = tile.label
                    textSize = 13f
                    maxLines = 1
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (active) activeTint else theme.primaryTextColor)
                }
                pill.addView(icon)
                pill.addView(tv)
                row.addView(pill)
            }
            binding.musicDownloadsGrid.addView(row)
        }
    }

    private fun updateLivePlayerPreview(theme: MusicTheme) {
        if (_binding == null) return
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val style = MusicThemeManager.getPlayerStyle(ctx)
        val seekStyle = MusicThemeManager.getSeekBarStyle(ctx)
        val styleLabel = when (style) {
            "vinyl_studio" -> "Studio Turntable"
            "violet_halo" -> "Violet Halo"
            "lime_volt" -> "Lime Studio"
            "nothing_dots" -> "Nothing Dot Widget"
            else -> "Ember Frosted"
        }
        val seekLabel = when (seekStyle) {
            "m3_pill" -> "Material Pill"
            "apple_bar" -> "Apple Bar"
            "nothing_dots" -> "Nothing Dots"
            else -> "Material Wavy"
        }
        binding.musicPreviewSub.text = "$styleLabel • $seekLabel • ${MusicThemeManager.getThumbCornerDp(ctx)}dp" +
            if (MusicThemeManager.isLiquidGlassEnabled(ctx)) " • Liquid Glass" else ""

        binding.musicPreviewMiniPhone.background = if (style == "vinyl_studio") {
            MusicThemeManager.pillDrawable(Color.parseColor("#FFFFFF"), Color.parseColor("#E3E7EF"), 16f, dp)
        } else {
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(ColorUtils.blendARGB(theme.bgTopColor, theme.accentColor, 0.36f), theme.bgBottomColor)
            ).apply {
                cornerRadius = 16f * dp
                setStroke((1.2f * dp).toInt().coerceAtLeast(1), theme.strokeColor)
            }
        }
        val artLp = binding.musicPreviewArtBox.layoutParams
        artLp.height = ((if (style == "ember_glass") 72 else 56) * dp).toInt()
        binding.musicPreviewArtBox.layoutParams = artLp
        val previewRadius = when (style) {
            "violet_halo" -> 32f
            "nothing_dots" -> 8f
            else -> (MusicThemeManager.getThumbCornerDp(ctx) * 0.65f).coerceIn(4f, 22f)
        }
        binding.musicPreviewArtBox.background = MusicThemeManager.pillDrawable(
            theme.surfaceColor,
            Color.TRANSPARENT,
            previewRadius,
            dp
        )
        binding.musicPreviewTitleBar.background = MusicThemeManager.pillDrawable(theme.primaryTextColor, Color.TRANSPARENT, 3f, dp)
        binding.musicPreviewSubBar.background = MusicThemeManager.pillDrawable(theme.mutedTextColor, Color.TRANSPARENT, 3f, dp)
        binding.musicPreviewSeekBar.background = MusicThemeManager.pillDrawable(theme.accentColor, Color.TRANSPARENT, 2f, dp)
        binding.musicPreviewPlayBadge.background = if (MusicThemeManager.isWavyPlayPause(ctx) && !theme.isNothingMono) {
            PolygonCookieDrawable(theme.accentColor, sides = 10, indent = 0.085f)
        } else {
            MusicThemeManager.ctaDrawable(theme, 11f, dp)
        }
    }

    private fun setupMusicSettingsUi() {
        val ctx = requireContext()
        val activeTheme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density

        binding.musicSettingsSearchBox.isVisible = false
        binding.musicSettingsFilterRow.isVisible = false
        binding.musicPlayerPreviewCard.isVisible = false
        binding.musicSettingsThemeTitle.isVisible = false
        binding.musicSettingsThemeSub.isVisible = false
        binding.musicThemeGrid.isVisible = false
        binding.musicSettingsStyleTitle.isVisible = false
        binding.musicPlayerStyleRow.isVisible = false
        binding.musicSettingsBottomTitle.isVisible = false
        binding.musicBottomStyleRow.isVisible = false
        binding.musicSettingsSeekTitle.isVisible = false
        binding.musicSeekStyleRow.isVisible = false
        binding.musicSettingsLyricsTitle.isVisible = false
        binding.musicLyricsStyleRow.isVisible = false
        binding.musicSettingsIconTitle.isVisible = false
        binding.musicAppIconRow.isVisible = false
        binding.musicSettingsQualityTitle.isVisible = false
        binding.musicQualityRow.isVisible = false
        binding.musicSettingsVideoTitle.isVisible = false
        binding.musicVideoQualityRow.isVisible = false

        val clean = binding.musicSettingsCleanList
        clean.removeAllViews()
        clean.isVisible = true

        fun addSectionHeader(title: String) {
            clean.addView(TextView(ctx).apply {
                text = title
                textSize = 11f
                letterSpacing = 0.08f
                typeface = if (activeTheme.isNothingMono) Typeface.MONOSPACE else Typeface.DEFAULT_BOLD
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(activeTheme.accentColor)
                setPadding((4 * dp).toInt(), (14 * dp).toInt(), 0, (8 * dp).toInt())
            })
        }

        fun addDialogRow(title: String, valueText: String, onClick: () -> Unit) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((14 * dp).toInt(), (13 * dp).toInt(), (14 * dp).toInt(), (13 * dp).toInt())
                background = if (activeTheme.isNothingMono) {
                    MusicThemeManager.dotCardDrawable(activeTheme, 16f, dp)
                } else {
                    MusicThemeManager.cardDrawable(activeTheme, 16f, dp)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    onClick()
                }
            }
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(ctx).apply {
                text = title
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(activeTheme.primaryTextColor)
            })
            col.addView(TextView(ctx).apply {
                text = valueText
                textSize = 11.5f
                setTextColor(activeTheme.mutedTextColor)
            })
            row.addView(col)
            row.addView(TextView(ctx).apply {
                text = "›"
                textSize = 18f
                setTextColor(activeTheme.accentColor)
            })
            clean.addView(row)
        }

        fun addToggleRow(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((14 * dp).toInt(), (11 * dp).toInt(), (12 * dp).toInt(), (11 * dp).toInt())
                background = if (activeTheme.isNothingMono) {
                    MusicThemeManager.dotCardDrawable(activeTheme, 16f, dp)
                } else {
                    MusicThemeManager.cardDrawable(activeTheme, 16f, dp)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
            }
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(ctx).apply {
                text = title
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(activeTheme.primaryTextColor)
            })
            col.addView(TextView(ctx).apply {
                text = subtitle
                textSize = 11.5f
                setTextColor(activeTheme.mutedTextColor)
            })
            val sw = com.google.android.material.materialswitch.MaterialSwitch(ctx).apply {
                isChecked = checked
                setOnCheckedChangeListener { btn, isChecked ->
                    MusicHaptics.confirm(btn)
                    onToggle(isChecked)
                }
            }
            row.setOnClickListener { sw.toggle() }
            row.addView(col)
            row.addView(sw)
            clean.addView(row)
        }

        addSectionHeader("APPEARANCE & APP LAYOUT")

        val curAppMode = when (MusicThemeManager.getAppearanceMode(ctx)) {
            "light" -> "Light Mode"
            "system" -> "Follow System"
            else -> "Dark Mode"
        }
        addDialogRow("Appearance Mode", curAppMode) {
            DotWaveDialogs.showSingleChoiceDialog(
                ctx = ctx,
                title = "Appearance Mode",
                subtitle = "Maintains colors across Home, Player & Sheets",
                options = listOf(
                    DotWaveDialogs.ChoiceOption("dark", "Dark Mode", "Deep OLED Black / Charcoal"),
                    DotWaveDialogs.ChoiceOption("light", "Light Mode", "Crisp Paper White & Dark Ink"),
                    DotWaveDialogs.ChoiceOption("system", "Follow System", "Auto-switch with device theme")
                ),
                selectedId = MusicThemeManager.getAppearanceMode(ctx)
            ) { opt ->
                MusicThemeManager.clearCustomTheme(ctx)
                MusicThemeManager.setAppearanceMode(ctx, opt.id)
                applyMusicThemeEverywhere()
            }
        }

        addDialogRow(
            "Custom Theme Studio",
            if (MusicThemeManager.isCustomThemeEnabled(ctx)) "Active • Custom Colors" else "Create your own theme"
        ) {
            DotWaveDialogs.showCustomThemeCreatorDialog(ctx) {
                applyMusicThemeEverywhere()
            }
        }

        val curIcon = com.dotwave.music.theme.LauncherIconManager.selectedOption(ctx)
        addDialogRow("App Launcher Icon", curIcon.name) {
            DotWaveDialogs.showIconGridPickerDialog(ctx, curIcon.id) { opt ->
                com.dotwave.music.theme.LauncherIconManager.setSelectedIcon(ctx, opt.id)
                com.dotwave.music.theme.LauncherIconManager.syncSelected(ctx, opt.id)
                setupMusicSettingsUi()
            }
        }

        val curLayoutId = MusicThemeManager.getHomeLayout(ctx)
        val curLayoutLabel = MusicThemeManager.appLayouts.firstOrNull { it.first == curLayoutId }?.second ?: "Nothing OS"
        addDialogRow("Home App Layout", curLayoutLabel) {
            DotWaveDialogs.showSingleChoiceDialog(
                ctx = ctx,
                title = "Choose App Layout",
                subtitle = "Changes Home & Player aesthetic while keeping all controls",
                options = MusicThemeManager.appLayouts.map { (id, name, desc) ->
                    DotWaveDialogs.ChoiceOption(id, name, desc)
                },
                selectedId = curLayoutId
            ) { opt ->
                MusicThemeManager.setHomeLayout(ctx, opt.id)
                applyMusicThemeEverywhere()
            }
        }

        val curLangIds = MusicThemeManager.getMusicLanguages(ctx)
        val curLangLabel = if (curLangIds.contains("all")) {
            "All Languages"
        } else {
            curLangIds.mapNotNull { id -> MusicThemeManager.musicLanguages.firstOrNull { it.first == id }?.second }
                .joinToString(", ")
                .ifBlank { "All Languages" }
        }
        addDialogRow("Music Languages", curLangLabel) {
            showLanguagePickerDialog(isFirstLaunch = false)
        }

        val curBottomStyle = MusicThemeManager.getMusicBottomStyle(ctx)
        val curBottomLabel = MusicThemeManager.musicBottomStyles.firstOrNull { it.first == curBottomStyle }?.second ?: "Nothing Dots"
        addDialogRow("Bottom Bar Style", curBottomLabel) {
            DotWaveDialogs.showSingleChoiceDialog(
                ctx = ctx,
                title = "Bottom Bar Style",
                options = MusicThemeManager.musicBottomStyles.map { (id, name) ->
                    DotWaveDialogs.ChoiceOption(id, name)
                },
                selectedId = curBottomStyle
            ) { opt ->
                MusicThemeManager.setMusicBottomStyle(ctx, opt.id)
                applyMusicThemeEverywhere()
            }
        }

        val curSeekStyle = MusicThemeManager.getSeekBarStyle(ctx)
        val curSeekLabel = when (curSeekStyle) {
            "nothing_dots" -> "Nothing Dots"
            "m3_wavy" -> "Material 3 Wavy"
            "m3_pill" -> "Material 3 Pill"
            else -> "Apple Bar"
        }
        addDialogRow("SeekBar Style", curSeekLabel) {
            DotWaveDialogs.showSingleChoiceDialog(
                ctx = ctx,
                title = "Player SeekBar Style",
                options = listOf(
                    DotWaveDialogs.ChoiceOption("nothing_dots", "Nothing Dots", "Dot-matrix track & red glow thumb"),
                    DotWaveDialogs.ChoiceOption("m3_wavy", "Material 3 Wavy", "Animated squiggle wave"),
                    DotWaveDialogs.ChoiceOption("m3_pill", "Material 3 Pill", "Thick pill bar"),
                    DotWaveDialogs.ChoiceOption("apple_bar", "Apple Bar", "Minimal smooth bar")
                ),
                selectedId = curSeekStyle
            ) { opt ->
                MusicThemeManager.setSeekBarStyle(ctx, opt.id)
                setupMusicSettingsUi()
            }
        }

        addSectionHeader("AUDIO & PLAYBACK")

        val curQuality = MusicThemeManager.getAudioQuality(ctx)
        addDialogRow("Streaming Quality", curQuality.uppercase()) {
            DotWaveDialogs.showSingleChoiceDialog(
                ctx = ctx,
                title = "Audio Streaming Quality",
                options = listOf(
                    DotWaveDialogs.ChoiceOption("auto", "Auto (Adaptive)", "Best quality for current network"),
                    DotWaveDialogs.ChoiceOption("320", "320 kbps HD", "Maximum AAC / MP3 fidelity"),
                    DotWaveDialogs.ChoiceOption("160", "160 kbps High", "Balanced quality & data"),
                    DotWaveDialogs.ChoiceOption("96", "96 kbps Saver", "Low data consumption")
                ),
                selectedId = curQuality
            ) { opt ->
                MusicThemeManager.setAudioQuality(ctx, opt.id)
                setupMusicSettingsUi()
            }
        }

        addDialogRow("Equalizer & Audio FX", "Preset, Bass Boost & Loudness") {
            MusicAudioFx.showSheet(requireActivity())
        }

        val sleepRem = MusicPlayerController.sleepTimerRemainingMs()
        val sleepSub = if (sleepRem > 0L) "Active • ${sleepRem / 60_000L + 1}m remaining" else "Off"
        addDialogRow("Sleep Timer", sleepSub) {
            DotWaveDialogs.showAnimatedSleepTimerDialog(ctx) {
                if (_binding != null && activeSection == "settings") setupMusicSettingsUi()
            }
        }

        addToggleRow(
            "Haptic Feedback",
            "Tactile clicks on buttons, tabs & sliders",
            MusicThemeManager.getHapticsEnabled(ctx)
        ) { MusicThemeManager.setHapticsEnabled(ctx, it) }

        addToggleRow(
            "Autoplay Similar Tracks",
            "Keep music flowing when queue ends",
            MusicThemeManager.isAutoplaySimilar(ctx)
        ) { MusicThemeManager.setAutoplaySimilar(ctx, it) }

        addSectionHeader("STORAGE & APP")

        addDialogRow("Downloads & Device Audio", "Manage offline vault & local songs") {
            (activity as? MainActivity)?.openDownloadsSection()
        }

        addDialogRow("Clear Stream & Image Cache", "Free up temporary storage") {
            DotWaveDialogs.showConfirmDialog(
                ctx = ctx,
                title = "Clear Cache?",
                message = "Clears temporary image and stream metadata caches. Downloaded songs stay safe.",
                confirmLabel = "Clear"
            ) {
                MusicRepository.clearTransientCaches()
                Toast.makeText(ctx, "Cache cleared", Toast.LENGTH_SHORT).show()
            }
        }

        addDialogRow("Orvi v1.0.0", "Package: com.dotwave.music") {
            Toast.makeText(ctx, "Orvi v1.0.0 • Nothing OS & Material Edition", Toast.LENGTH_SHORT).show()
        }
        return
        @Suppress("UNREACHABLE_CODE")

        // 0. Category Filter Pills + Live Player Style Preview
        binding.musicSettingsFilterRow.removeAllViews()
        listOf(
            "all" to "All",
            "appearance" to "Appearance",
            "audio" to "Audio & DSP",
            "video" to "Video & Player",
            "storage" to "Storage"
        ).forEach { (catId, label) ->
            val on = settingsCategory == catId
            binding.musicSettingsFilterRow.addView(TextView(ctx).apply {
                text = label
                textSize = 12f
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
                background = if (on) MusicThemeManager.ctaDrawable(activeTheme, 18f, dp)
                else MusicThemeManager.pillDrawable(activeTheme.surfaceColor, activeTheme.strokeColor, 18f, dp)
                setPadding((14 * dp).toInt(), (7 * dp).toInt(), (14 * dp).toInt(), (7 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    settingsCategory = catId
                    setupMusicSettingsUi()
                }
            })
        }
        updateLivePlayerPreview(activeTheme)

        val q = settingsQuery.trim().lowercase()
        val showAppearance = (settingsCategory == "all" || settingsCategory == "appearance") &&
            (q.isBlank() || "theme appearance layout liquid glass seekbar icon style".contains(q))
        val showAudio = (settingsCategory == "all" || settingsCategory == "audio") &&
            (q.isBlank() || "audio quality equalizer dsp bitrate autoplay lyrics haptics".contains(q))
        val showVideo = (settingsCategory == "all" || settingsCategory == "video") &&
            (q.isBlank() || "video quality player cinema preview codec swipe".contains(q))

        binding.musicPlayerPreviewCard.isVisible = showAppearance || showVideo
        binding.musicSettingsThemeTitle.isVisible = showAppearance
        binding.musicSettingsThemeSub.isVisible = showAppearance
        binding.musicThemeGrid.isVisible = showAppearance
        binding.musicSettingsStyleTitle.isVisible = showAppearance || showVideo
        binding.musicPlayerStyleRow.isVisible = showAppearance || showVideo
        binding.musicSettingsBottomTitle.isVisible = showAppearance
        binding.musicBottomStyleRow.isVisible = showAppearance
        binding.musicSettingsSeekTitle.isVisible = showAppearance || showVideo
        binding.musicSeekStyleRow.isVisible = showAppearance || showVideo
        binding.musicSettingsLyricsTitle.isVisible = showAppearance || showAudio
        binding.musicLyricsStyleRow.isVisible = showAppearance || showAudio
        binding.musicSettingsIconTitle.isVisible = false
        (binding.musicAppIconRow.parent as? View)?.isVisible = false
        binding.musicAppIconRow.isVisible = false
        binding.musicSettingsQualityTitle.isVisible = showAudio
        binding.musicQualityRow.isVisible = showAudio
        binding.musicSettingsVideoTitle.isVisible = showVideo
        binding.musicVideoQualityRow.isVisible = showVideo

        // 1. Independent Music Themes Grid (2-column visual swatch cards + Follow System)
        val rawThemeId = MusicThemeManager.rawThemeId(ctx)
        binding.musicThemeGrid.removeAllViews()
        val sysCard = TextView(ctx).apply {
            text = if (rawThemeId == "follow_system") "Follow Device System Theme ✓ (Active)" else "Follow Device System Theme (Auto Light / Dark)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (rawThemeId == "follow_system") MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
            background = if (rawThemeId == "follow_system") MusicThemeManager.ctaDrawable(activeTheme, 16f, dp)
            else if (activeTheme.isNothingMono) MusicThemeManager.dotCardDrawable(activeTheme, 16f, dp)
            else MusicThemeManager.cardDrawable(activeTheme, 16f, dp)
            setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.confirm(it)
                MusicThemeManager.setTheme(ctx, "follow_system")
                applyMusicThemeEverywhere()
            }
        }
        binding.musicThemeGrid.addView(sysCard)

        MusicThemeManager.themes.chunked(2).forEach { pair ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * dp).toInt() }
            }
            pair.forEachIndexed { idx, t ->
                val selected = rawThemeId != "follow_system" && t.id == activeTheme.id
                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
                    background = if (t.isNothingMono) {
                        MusicThemeManager.dotCardDrawable(t, 18f, dp, highlighted = selected)
                    } else {
                        MusicThemeManager.cardDrawable(t, 18f, dp, highlighted = selected)
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx == 0) marginEnd = (10 * dp).toInt()
                    }
                    setOnClickListener { v ->
                        MusicHaptics.confirm(v)
                        MusicThemeManager.setTheme(ctx, t.id)
                        applyMusicThemeEverywhere()
                    }
                }
                val topRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val swatch = View(ctx).apply {
                    background = GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(t.accentColor, t.accentEndColor)
                    ).apply { cornerRadius = 10f * dp }
                    layoutParams = LinearLayout.LayoutParams((20 * dp).toInt(), (20 * dp).toInt()).apply {
                        marginEnd = (8 * dp).toInt()
                    }
                }
                val titleTv = TextView(ctx).apply {
                    text = if (selected) "${t.name} ✓" else t.name
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(t.primaryTextColor)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val modeChip = TextView(ctx).apply {
                    text = t.modeBadge
                    textSize = 9f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(t.accentColor)
                    setPadding((6 * dp).toInt(), (2 * dp).toInt(), (6 * dp).toInt(), (2 * dp).toInt())
                    background = MusicThemeManager.pillDrawable(
                        ColorUtils.setAlphaComponent(t.accentColor, 34),
                        Color.TRANSPARENT,
                        6f,
                        dp
                    )
                }
                topRow.addView(swatch)
                topRow.addView(titleTv)
                topRow.addView(modeChip)

                val subTv = TextView(ctx).apply {
                    text = t.tagline
                    textSize = 11f
                    setTextColor(t.mutedTextColor)
                    setPadding(0, (5 * dp).toInt(), 0, 0)
                }
                card.addView(topRow)
                card.addView(subTv)
                row.addView(card)
            }
            if (pair.size == 1) {
                row.addView(View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
            }
            binding.musicThemeGrid.addView(row)
        }

        binding.musicThemeGrid.addView(TextView(ctx).apply {
            text = "Accent Color Override"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(activeTheme.primaryTextColor)
            setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
        })
        val curAccent = MusicThemeManager.getAccentColorOverride(ctx)
        val accentScroll = android.widget.HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false }
        val accentRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        MusicThemeManager.accentColorSwatches.forEach { (swatchCol, swatchName) ->
            val on = curAccent == swatchCol
            val chip = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((10 * dp).toInt(), (7 * dp).toInt(), (12 * dp).toInt(), (7 * dp).toInt())
                background = if (on) MusicThemeManager.pillDrawable(
                    ColorUtils.setAlphaComponent(activeTheme.accentColor, 48),
                    activeTheme.accentColor,
                    18f,
                    dp
                ) else MusicThemeManager.cardDrawable(activeTheme, 18f, dp)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * dp).toInt(); bottomMargin = (10 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.confirm(it)
                    MusicThemeManager.setAccentColorOverride(ctx, swatchCol)
                    applyMusicThemeEverywhere()
                }
            }
            val dotCol = if (swatchCol == 0) activeTheme.accentColor else swatchCol
            chip.addView(View(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(dotCol)
                    setStroke((1f * dp).toInt().coerceAtLeast(1), Color.parseColor("#66FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams((14 * dp).toInt(), (14 * dp).toInt()).apply {
                    marginEnd = (6 * dp).toInt()
                }
            })
            chip.addView(TextView(ctx).apply {
                text = if (on) "$swatchName ✓" else swatchName
                textSize = 11.5f
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(activeTheme.primaryTextColor)
            })
            accentRow.addView(chip)
        }
        accentScroll.addView(accentRow)
        binding.musicThemeGrid.addView(accentScroll)

        // Echo Corner Radius + MiniPlayer Background Style rows
        binding.musicThemeGrid.addView(TextView(ctx).apply {
            text = "Artwork Corner Radius & MiniPlayer Surface"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(activeTheme.primaryTextColor)
            setPadding(0, (6 * dp).toInt(), 0, (8 * dp).toInt())
        })
        val curCorner = MusicThemeManager.getThumbCornerDp(ctx)
        val cornerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (8 * dp).toInt()
            }
        }
        listOf(10 to "Sharp 10dp", 18 to "Soft 18dp", 24 to "Echo 24dp", 30 to "Apple 30dp").forEachIndexed { i, (dpVal, lbl) ->
            val on = curCorner == dpVal
            cornerRow.addView(TextView(ctx).apply {
                text = lbl
                textSize = 11f
                gravity = Gravity.CENTER
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
                background = if (on) MusicThemeManager.ctaDrawable(activeTheme, 14f, dp) else MusicThemeManager.cardDrawable(activeTheme, 14f, dp)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i < 3) marginEnd = (6 * dp).toInt()
                }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    MusicThemeManager.setThumbCornerDp(ctx, dpVal)
                    setupMusicSettingsUi()
                }
            })
        }
        binding.musicThemeGrid.addView(cornerRow)

        val curMiniBg = MusicThemeManager.getMiniBgStyle(ctx)
        val miniBgRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (6 * dp).toInt()
            }
        }
        listOf("follow" to "Follow", "dynamic" to "Art Tint", "glass" to "Glass", "oled" to "OLED").forEachIndexed { i, (mId, lbl) ->
            val on = curMiniBg == mId
            miniBgRow.addView(TextView(ctx).apply {
                text = lbl
                textSize = 11f
                gravity = Gravity.CENTER
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
                background = if (on) MusicThemeManager.ctaDrawable(activeTheme, 14f, dp) else MusicThemeManager.cardDrawable(activeTheme, 14f, dp)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i < 3) marginEnd = (6 * dp).toInt()
                }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    MusicThemeManager.setMiniBgStyle(ctx, mId)
                    (activity as? MainActivity)?.applyThemeChrome()
                    setupMusicSettingsUi()
                }
            })
        }
        binding.musicThemeGrid.addView(miniBgRow)

        // 2. Player Layout Style Selector (5 Clean Architectures)
        binding.musicPlayerStyleRow.removeAllViews()
        val curStyle = MusicThemeManager.getPlayerStyle(ctx)
        val styleEntries = MusicThemeManager.nowPlayingStyles
        styleEntries.forEachIndexed { idx, (styleId, label) ->
            val on = curStyle == styleId
            val tv = TextView(ctx).apply {
                text = label
                textSize = 12f
                gravity = Gravity.CENTER
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
                setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
                background = if (on) {
                    MusicThemeManager.ctaDrawable(activeTheme, 16f, dp)
                } else {
                    MusicThemeManager.cardDrawable(activeTheme, 16f, dp)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (idx < styleEntries.lastIndex) marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    MusicThemeManager.setPlayerStyle(ctx, styleId)
                    setupMusicSettingsUi()
                }
            }
            binding.musicPlayerStyleRow.addView(tv)
        }

        // 2a. Music Bottom Navigation Bar Style Selector
        binding.musicBottomStyleRow.removeAllViews()
        val curBottom = MusicThemeManager.getMusicBottomStyle(ctx)
        MusicThemeManager.musicBottomStyles.forEachIndexed { idx, (bId, bLabel) ->
            val on = curBottom == bId
            val tv = TextView(ctx).apply {
                text = bLabel
                textSize = 12f
                gravity = Gravity.CENTER
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
                setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
                background = if (on) {
                    MusicThemeManager.ctaDrawable(activeTheme, 16f, dp)
                } else {
                    MusicThemeManager.cardDrawable(activeTheme, 16f, dp)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (idx < MusicThemeManager.musicBottomStyles.lastIndex) marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.confirm(it)
                    MusicThemeManager.setMusicBottomStyle(ctx, bId)
                    setupMusicSettingsUi()
                    (activity as? MainActivity)?.applyThemeChrome()
                }
            }
            binding.musicBottomStyleRow.addView(tv)
        }

        // 2b. Material SeekBar Style Selector
        binding.musicSeekStyleRow.removeAllViews()
        val curSeek = MusicThemeManager.getSeekBarStyle(ctx)
        listOf(
            "m3_wavy" to "Material Wavy",
            "m3_pill" to "Material Pill",
            "apple_bar" to "Apple Smooth",
            "nothing_dots" to "Nothing Dots"
        ).forEachIndexed { idx, (seekId, label) ->
            val on = curSeek == seekId
            val tv = TextView(ctx).apply {
                text = label
                textSize = 12f
                gravity = Gravity.CENTER
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
                setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
                background = if (on) {
                    MusicThemeManager.ctaDrawable(activeTheme, 16f, dp)
                } else {
                    MusicThemeManager.cardDrawable(activeTheme, 16f, dp)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (idx < 3) marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    MusicThemeManager.setSeekBarStyle(ctx, seekId)
                    setupMusicSettingsUi()
                }
            }
            binding.musicSeekStyleRow.addView(tv)
        }

        // 2b-ii. Lyrics Display Style Selector (5 Distinct Synced Lyrics Looks)
        binding.musicLyricsStyleRow.removeAllViews()
        val curLyrics = MusicThemeManager.getLyricsStyle(ctx)
        MusicThemeManager.lyricsStyles.forEachIndexed { idx, (lId, lLabel) ->
            val on = curLyrics == lId
            val tv = TextView(ctx).apply {
                text = lLabel
                textSize = 12f
                gravity = Gravity.CENTER
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
                setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
                background = if (on) {
                    MusicThemeManager.ctaDrawable(activeTheme, 16f, dp)
                } else {
                    MusicThemeManager.cardDrawable(activeTheme, 16f, dp)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (idx < MusicThemeManager.lyricsStyles.lastIndex) marginEnd = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    MusicThemeManager.setLyricsStyle(ctx, lId)
                    setupMusicSettingsUi()
                }
            }
            binding.musicLyricsStyleRow.addView(tv)
        }

        // App Launcher Icon picker removed per simplified studio settings
        binding.musicAppIconRow.removeAllViews()

        // 3. Audio Streaming Quality Pills
        binding.musicQualityRow.removeAllViews()
        val curQual = MusicThemeManager.getAudioQuality(ctx)
        listOf(
            "auto" to "Auto",
            "320" to "320k HD",
            "160" to "160k HQ",
            "96" to "96k Saver"
        ).forEachIndexed { idx, (qId, label) ->
            val on = curQual == qId
            val tv = TextView(ctx).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
                setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
                background = if (on) {
                    MusicThemeManager.ctaDrawable(activeTheme, 14f, dp)
                } else {
                    MusicThemeManager.cardDrawable(activeTheme, 14f, dp)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 3) marginEnd = (7 * dp).toInt()
                }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    MusicPlayerController.setAudioQuality(ctx, qId)
                    setupMusicSettingsUi()
                }
            }
            binding.musicQualityRow.addView(tv)
        }

        // 3b. Music Video Playback Quality Pills
        binding.musicVideoQualityRow.removeAllViews()
        val curVidQual = MusicThemeManager.getPreferredVideoQuality(ctx)
        listOf(
            "auto" to "Auto",
            "1080" to "1080p",
            "720" to "720p",
            "480" to "480p",
            "360" to "360p"
        ).forEachIndexed { idx, (vqId, label) ->
            val on = curVidQual == vqId
            val tv = TextView(ctx).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (on) MusicThemeManager.ctaTextColor(activeTheme) else activeTheme.primaryTextColor)
                setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
                background = if (on) MusicThemeManager.ctaDrawable(activeTheme, 14f, dp)
                else MusicThemeManager.cardDrawable(activeTheme, 14f, dp)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 4) marginEnd = (6 * dp).toInt()
                }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    MusicThemeManager.setPreferredVideoQuality(ctx, vqId)
                    setupMusicSettingsUi()
                }
            }
            binding.musicVideoQualityRow.addView(tv)
        }

        // 4. Echo-Style Grouped Settings Cards (Rounded Group Containers + Material Switch Toggles)
        binding.musicSettingsActions.removeAllViews()
        data class SettingEntry(
            val cat: String,
            val title: String,
            val sub: String,
            val checked: Boolean? = null,
            val onAction: (Boolean) -> Unit
        )

        val eqSpec = MusicAudioFx.presets.firstOrNull { it.id == MusicThemeManager.getEqPreset(ctx) }
        val allEntries = listOf(
            SettingEntry("audio", "Audio Lab • Equalizer, Bass & Loudness", "Active preset: ${eqSpec?.name ?: "Studio Flat"} • Boost ${MusicThemeManager.getLoudnessBoost(ctx) / 10}%") {
                MusicAudioFx.showSheet(ctx)
            },
            SettingEntry("audio", "Smooth Track Crossfade (${MusicThemeManager.getCrossfadeSec(ctx).let { if (it == 0) "Off" else "${it}s" }})", "Tap to cycle 0s / 2s / 4s / 6s smooth transition") {
                val choices = listOf(0, 2, 4, 6)
                val next = choices[(choices.indexOf(MusicThemeManager.getCrossfadeSec(ctx)) + 1) % choices.size]
                MusicThemeManager.setCrossfadeSec(ctx, next)
                setupMusicSettingsUi()
            },
            SettingEntry("appearance", "Expressive Scalloped Play Button", "Use Echo 12-lobed Material Expressive play/pause shape", MusicThemeManager.isWavyPlayPause(ctx)) { v ->
                MusicThemeManager.setWavyPlayPause(ctx, v)
                (activity as? MainActivity)?.applyThemeChrome()
                updateLivePlayerPreview(activeTheme)
            },
            SettingEntry("appearance", "Rotating Artwork Disc", "Rotate cover art or turntable smoothly during playback", MusicThemeManager.isRotatingArt(ctx)) { v ->
                MusicThemeManager.setRotatingArt(ctx, v)
            },
            SettingEntry("appearance", "Show Home Hero Carousel", "Display large peek carousel on Music Home", MusicThemeManager.isShowHeroCarousel(ctx)) { v ->
                MusicThemeManager.setShowHeroCarousel(ctx, v)
                applySectionVisibility()
            },
            SettingEntry("appearance", "Show Quick Dial Tiles", "Display 2-column Quick Spin grid on Home", MusicThemeManager.isShowQuickDial(ctx)) { v ->
                MusicThemeManager.setShowQuickDial(ctx, v)
                applySectionVisibility()
            },
            SettingEntry("appearance", "Liquid Glass (Beta)", "Frosted glass mini player & floating navigation", MusicThemeManager.isLiquidGlassEnabled(ctx)) { v ->
                MusicThemeManager.setLiquidGlassEnabled(ctx, v)
                (activity as? MainActivity)?.applyThemeChrome()
                updateLivePlayerPreview(activeTheme)
            },
            SettingEntry("appearance", "Album Art Theme Recoloring", "Tint Now Playing & mini player from cover art", MusicThemeManager.isDynamicArtworkColors(ctx)) { v ->
                MusicThemeManager.setDynamicArtworkColors(ctx, v)
            },
            SettingEntry("video", "Video Backdrop Behind Controls", "Crop & loop song video behind player UI & lyrics", MusicThemeManager.isVideoBgEnabled(ctx)) { v ->
                MusicThemeManager.setVideoBgEnabled(ctx, v)
            },
            SettingEntry("video", "Show Codec Badge on Player", "Display audio bitrate / source pill above title", MusicThemeManager.isShowCodecBadge(ctx)) { v ->
                MusicThemeManager.setShowCodecBadge(ctx, v)
            },
            SettingEntry("video", "Swipe Track & Lyrics Gestures", "Double-tap seek & swipe artist area to change track", MusicThemeManager.isSwipeToChangeSong(ctx)) { v ->
                MusicThemeManager.setSwipeToChangeSong(ctx, v)
            },
            SettingEntry("audio", "SponsorBlock Auto-Skip", "Automatically skip non-music intros & outros", MusicThemeManager.isSponsorBlockEnabled(ctx)) { v ->
                MusicThemeManager.setSponsorBlockEnabled(ctx, v)
            },
            SettingEntry("audio", "Listening Stats & Wrapped Recap", "${MusicLibraryStore.getListeningStats(ctx).totalPlays} plays recorded") {
                DotWaveDialogs.showListeningStatsDialog(ctx)
            },
            SettingEntry("audio", "Autoplay Similar Queue", "Continue recommendations after queue ends", MusicThemeManager.isAutoplaySimilar(ctx)) { v ->
                MusicThemeManager.setAutoplaySimilar(ctx, v)
            },
            SettingEntry("audio", "Resume Last Session on Launch", "Restore last played track inside mini player", MusicThemeManager.isResumeLastSession(ctx)) { v ->
                MusicThemeManager.setResumeLastSession(ctx, v)
            },
            SettingEntry("audio", "Auto-Scroll Synced Lyrics", "Follow playback progress automatically", MusicThemeManager.getAutoLyrics(ctx)) { v ->
                MusicThemeManager.setAutoLyrics(ctx, v)
            },
            SettingEntry("appearance", "Tactile Haptics", "Subtle vibration feedback on seek & controls", MusicThemeManager.getHapticsEnabled(ctx)) { v ->
                MusicThemeManager.setHapticsEnabled(ctx, v)
            },
            SettingEntry("appearance", "Reduced Motion", "Minimize cover scale & seekbar animations", MusicThemeManager.isReducedMotion(ctx)) { v ->
                MusicThemeManager.setReducedMotion(ctx, v)
            },
            SettingEntry("storage", "Download Over Wi-Fi Only", "Block mobile data audio downloads", MusicThemeManager.isWifiOnlyDownloads(ctx)) { v ->
                MusicThemeManager.setWifiOnlyDownloads(ctx, v)
            },
            SettingEntry("storage", "Import Device Audio", "Load local MP3, M4A, or FLAC files") {
                localAudioPicker.launch(arrayOf("audio/*"))
            },
            SettingEntry("storage", "Clear Search & Stream Cache", "Free temporary catalog & lyrics cache") {
                MusicRepository.clearTransientCaches()
                Toast.makeText(ctx, "Music cache cleared", Toast.LENGTH_SHORT).show()
            },
            SettingEntry("storage", "Open Offline Music Vault", "Manage downloaded tracks & device audio") {
                (requireActivity() as? MainActivity)?.openDownloadsSection()
            },
            SettingEntry("storage", "Orvi Audio Studio", "v1.0.0 • Open-Source Dot-Matrix Edition") { }
        )

        val groups = listOf(
            "audio" to "AUDIO & PLAYBACK",
            "appearance" to "PERSONALIZATION & LOOK",
            "video" to "PLAYER & VIDEO",
            "storage" to "STORAGE & SYSTEM"
        )

        groups.forEach { (catKey, catHeader) ->
            if (settingsCategory != "all" && settingsCategory != catKey) return@forEach
            val matching = allEntries.filter { e ->
                e.cat == catKey && (q.isBlank() || e.title.contains(q, true) || e.sub.contains(q, true))
            }
            if (matching.isEmpty()) return@forEach

            binding.musicSettingsActions.addView(TextView(ctx).apply {
                text = catHeader
                textSize = 11f
                letterSpacing = 0.08f
                setTypeface(null, Typeface.BOLD)
                setTextColor(activeTheme.accentColor)
                setPadding((4 * dp).toInt(), (10 * dp).toInt(), 0, (6 * dp).toInt())
            })

            val groupCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = MusicThemeManager.cardDrawable(activeTheme, 20f, dp)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * dp).toInt() }
            }

            matching.forEachIndexed { idx, entry ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((16 * dp).toInt(), (13 * dp).toInt(), (14 * dp).toInt(), (13 * dp).toInt())
                }
                val col = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (10 * dp).toInt()
                    }
                }
                col.addView(TextView(ctx).apply {
                    text = entry.title
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(activeTheme.primaryTextColor)
                })
                col.addView(TextView(ctx).apply {
                    text = entry.sub
                    textSize = 11.5f
                    setTextColor(activeTheme.mutedTextColor)
                    setPadding(0, (2 * dp).toInt(), 0, 0)
                })
                row.addView(col)

                if (entry.checked != null) {
                    val sw = MaterialSwitch(ctx).apply {
                        isChecked = entry.checked
                        setOnCheckedChangeListener { buttonView, isChecked ->
                            MusicHaptics.tick(buttonView)
                            entry.onAction(isChecked)
                        }
                    }
                    row.addView(sw)
                    row.setOnClickListener { sw.toggle() }
                } else {
                    row.addView(TextView(ctx).apply {
                        text = "›"
                        textSize = 18f
                        setTextColor(activeTheme.mutedTextColor)
                    })
                    row.setOnClickListener {
                        MusicHaptics.tick(it)
                        entry.onAction(true)
                    }
                }
                groupCard.addView(row)
                if (idx < matching.lastIndex) {
                    groupCard.addView(View(ctx).apply {
                        setBackgroundColor(ColorUtils.setAlphaComponent(activeTheme.strokeColor, 145))
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (1 * dp).toInt().coerceAtLeast(1)).apply {
                            marginStart = (16 * dp).toInt()
                            marginEnd = (16 * dp).toInt()
                        }
                    })
                }
            }
            binding.musicSettingsActions.addView(groupCard)
        }
    }

    private fun applyMusicThemeEverywhere() {
        applyThemeStyles()
        (activity as? MainActivity)?.applyThemeChrome()
        if (activeSection == "settings") {
            // Fast path: update theme swatch borders & settings pills immediately, defer offscreen Discover/Downloads grids
            themeAdaptersDirty = true
            setupMusicSettingsUi()
            return
        }
        themeAdaptersDirty = false
        setupPlatformSwitcher()
        setupCategoryPills()
        setupSourcePills()
        setupChips()
        setupSearchDiscoveryChips()
        setupSearchCategoryPills()
        setupLibraryGrid()
        setupDownloadsGrid()
        if (visibleTracks.size >= 4) setupQuickDialGrid(visibleTracks)
        heroAdapter.notifyDataSetChanged()
        updateHeroDots(binding.musicHeroPager.currentItem.coerceIn(0, (heroAdapter.itemCount - 1).coerceAtLeast(0)), heroAdapter.itemCount)
        artistAdapter.notifyDataSetChanged()
        collectionAdapter.notifyDataSetChanged()
        videoAdapter.notifyDataSetChanged()
        trackAdapter.notifyDataSetChanged()
    }

    private fun setupChips() {
        val ctx = requireContext()
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicChipsRow.removeAllViews()

        // Circular Shuffle / Random Playlist Mix Chip first (like Echo screenshot)
        val randBtn = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_shuffle)
            imageTintList = ColorStateList.valueOf(MusicThemeManager.ctaTextColor(theme))
            setPadding((9 * dp).toInt(), (9 * dp).toInt(), (9 * dp).toInt(), (9 * dp).toInt())
            background = MusicThemeManager.ctaDrawable(theme, 18f, dp)
            layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()).apply {
                marginEnd = (8 * dp).toInt()
            }
            contentDescription = "Random Song / Surprise Playlist"
            setOnClickListener { playRandomPlaylistMix() }
        }
        binding.musicChipsRow.addView(randBtn)

        val baseMoods = when (sourceFilter) {
            MusicSourceFilter.YOUTUBE -> ytMoods
            MusicSourceFilter.SPOTIFY -> spMoods
            else -> jioMoods
        }
        val taste = MusicRepository.analyzeListeningTaste(
            MusicPlayerController.getRecentTracks(ctx),
            MusicPlayerController.getLikedTracks(ctx)
        )
        val activeMoodList = if (taste != null) {
            val matchedTop = baseMoods.firstOrNull {
                it.contains(taste.topMoodLabel, true) || taste.topMoodLabel.contains(it, true)
            }
            (listOf("Trending", "For You") +
                listOfNotNull(matchedTop) +
                baseMoods.filterNot { it == "Trending" || it == matchedTop })
                .distinct()
        } else {
            baseMoods
        }
        if (selectedMood !in activeMoodList) selectedMood = activeMoodList.first()
        val activeTextCol = MusicThemeManager.ctaTextColor(theme)
        for (mood in activeMoodList) {
            val active = mood == selectedMood
            val chip = TextView(ctx).apply {
                text = mood
                textSize = 12.5f
                setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (active) activeTextCol else theme.primaryTextColor)
                setPadding((15 * dp).toInt(), (8 * dp).toInt(), (15 * dp).toInt(), (8 * dp).toInt())
                background = if (active) {
                    MusicThemeManager.ctaDrawable(theme, 20f, dp)
                } else {
                    MusicThemeManager.pillDrawable(
                        ColorUtils.setAlphaComponent(theme.surfaceColor, if (theme.isLight) 235 else 195),
                        theme.strokeColor,
                        20f,
                        dp
                    )
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (8 * dp).toInt()
                }
                setOnClickListener {
                    selectedMood = mood
                    setupChips()
                    onMoodSelected(mood)
                }
            }
            binding.musicChipsRow.addView(chip)
        }
    }

    private fun setupSearchAndActions() {
        binding.btnMusicRefresh.setOnClickListener {
            MusicHaptics.tick(it)
            refreshMusicHome()
        }
        binding.btnAudioFx.setOnClickListener {
            MusicHaptics.tick(it)
            MusicAudioFx.showSheet(requireContext())
        }
        binding.btnMusicTopSearch.setOnClickListener {
            MusicHaptics.tick(it)
            (activity as? MainActivity)?.switchToMusicMode("search") ?: setMusicSection("search")
            binding.musicSearchInput.post {
                if (_binding == null) return@post
                binding.musicSearchInput.requestFocus()
                val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(binding.musicSearchInput, InputMethodManager.SHOW_IMPLICIT)
            }
        }
        binding.musicHomePlayPill.setOnClickListener {
            MusicHaptics.confirm(it)
            if (visibleTracks.isNotEmpty()) {
                MusicPlayerController.playQueue(requireContext(), visibleTracks, 0)
                NowPlayingSheet.show(requireContext(), viewLifecycleOwner)
            }
        }
        binding.musicHomeShufflePill.setOnClickListener {
            MusicHaptics.confirm(it)
            if (visibleTracks.isNotEmpty()) {
                val shuffled = visibleTracks.shuffled()
                MusicPlayerController.playQueue(requireContext(), shuffled, 0)
                NowPlayingSheet.show(requireContext(), viewLifecycleOwner)
            }
        }
        binding.btnRandomMix.setOnClickListener {
            MusicHaptics.confirm(it)
            playRandomPlaylistMix()
        }
        binding.btnMusicAccount.setOnClickListener {
            MusicHaptics.tick(it)
            showMusicHubSheet()
        }
        binding.btnMusicSettings.setOnClickListener {
            MusicHaptics.tick(it)
            (activity as? MainActivity)?.openMusicSettingsSection()
        }
        binding.musicSettingsSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                settingsQuery = s?.toString().orEmpty()
                if (activeSection == "settings") setupMusicSettingsUi()
            }
        })
        binding.btnQuickHistory.setOnClickListener {
            libraryTab = "recent"
            (requireActivity() as? MainActivity)?.switchToMusicMode("library")
        }
        binding.btnQuickLiked.setOnClickListener {
            libraryTab = "liked"
            (requireActivity() as? MainActivity)?.switchToMusicMode("library")
        }
        binding.btnLocalMp3.setOnClickListener {
            localAudioPicker.launch(arrayOf("audio/*"))
        }
        binding.musicClearSearchHistoryBtn.setOnClickListener {
            MusicHaptics.tick(it)
            MusicLibraryStore.clearSearchHistory(requireContext())
            setupSearchDiscoveryChips()
        }
        binding.musicDlWifiChip.setOnClickListener {
            MusicHaptics.tick(it)
            val next = !MusicThemeManager.isWifiOnlyDownloads(requireContext())
            MusicThemeManager.setWifiOnlyDownloads(requireContext(), next)
            applyThemeStyles()
            Toast.makeText(requireContext(), if (next) "Wi-Fi Only Downloads ON" else "Wi-Fi Only Downloads OFF", Toast.LENGTH_SHORT).show()
        }
        binding.musicDlClearAllBtn.setOnClickListener {
            val ctx = requireContext()
            val audioItems = OfflineDownloadManager.getAll(ctx).filter { it.isAudio }
            if (audioItems.isEmpty()) {
                Toast.makeText(ctx, "No offline songs to clear", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AlertDialog.Builder(ctx)
                .setTitle("Clear Offline Audio?")
                .setMessage("Remove all ${audioItems.size} downloaded songs from device storage?")
                .setPositiveButton("Clear All") { _, _ ->
                    audioItems.forEach { OfflineDownloadManager.cancelOrDelete(ctx, it.id) }
                    showDownloadsTracks()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        binding.musicDlSegVault.setOnClickListener {
            MusicHaptics.tick(it)
            downloadsTab = "all"
            setupDownloadsGrid()
            showDownloadsTracks()
        }
        binding.musicDlSegLocal.setOnClickListener {
            MusicHaptics.tick(it)
            downloadsTab = "local"
            val ctx = context ?: return@setOnClickListener
            if (!hasAudioPermission(ctx)) {
                audioPermLauncher.launch(requiredAudioPermission())
            } else if (cachedDeviceAudio.isEmpty()) {
                fetchDeviceAudioTracks()
            }
            setupDownloadsGrid()
            showDownloadsTracks()
        }

        binding.musicLibrarySortBtn.setOnClickListener {
            MusicHaptics.tick(it)
            librarySortMode = when (librarySortMode) {
                "recent" -> "title"
                "title" -> "duration"
                else -> "recent"
            }
            showLibraryContent()
        }
        binding.musicLibraryFilterInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (activeSection == "library" && !inlineDetailActive) {
                    showLibraryContent()
                }
            }
        })

        binding.musicPlayAllBtn.setOnClickListener {
            if (visibleTracks.isNotEmpty()) {
                MusicPlayerController.playQueue(requireContext(), visibleTracks, 0)
                NowPlayingSheet.show(requireContext(), viewLifecycleOwner)
            }
        }
        binding.musicRandomMixBtn.setOnClickListener {
            MusicHaptics.confirm(it)
            val list = visibleTracks.ifEmpty { homeFeed?.trendingTracks.orEmpty() }
            if (list.isNotEmpty()) {
                MusicPlayerController.playQueue(requireContext(), list, 0)
                MusicFlowActivity.launch(requireContext(), list, 0)
            } else {
                playRandomPlaylistMix()
            }
        }
        binding.musicDetailBackBtn.setOnClickListener {
            closeInlineDetail()
        }
        binding.musicDetailPlayAllBtn.setOnClickListener {
            if (visibleTracks.isNotEmpty()) {
                MusicPlayerController.playQueue(requireContext(), visibleTracks, 0)
                NowPlayingSheet.show(requireContext(), viewLifecycleOwner)
            }
        }
        binding.musicDetailShuffleBtn.setOnClickListener {
            if (visibleTracks.isNotEmpty()) {
                MusicPlayerController.playQueue(requireContext(), visibleTracks.shuffled(), 0)
                NowPlayingSheet.show(requireContext(), viewLifecycleOwner)
            }
        }
        binding.musicDetailSecondaryBtn.setOnClickListener {
            val ctx = requireContext()
            val art = openedArtist
            if (detailIsArtist && art != null) {
                val nowFollowed = MusicLibraryStore.toggleFollowArtist(ctx, art)
                binding.musicDetailSecondaryBtn.text = if (nowFollowed) "Following ✓" else "+ Follow"
                return@setOnClickListener
            }
            if (openedUserPlaylistId.isNotBlank()) {
                val pl = MusicLibraryStore.getPlaylists(ctx).firstOrNull { it.id == openedUserPlaylistId }
                if (pl != null) showRenameOrDeletePlaylistDialog(pl)
                return@setOnClickListener
            }
            if (visibleTracks.isNotEmpty()) {
                visibleTracks.take(15).forEach { downloadSong(it) }
                Toast.makeText(ctx, "Queued ${minOf(visibleTracks.size, 15)} tracks for offline download", Toast.LENGTH_SHORT).show()
            }
        }
        binding.musicTracksHeader.setOnClickListener {
            if (activeSection == "discover" && !inlineDetailActive && visibleTracks.size > 4) {
                MusicHaptics.tick(it)
                openFullSongList()
            }
        }
        binding.musicTracksSeeAllBtn.setOnClickListener {
            MusicHaptics.tick(it)
            openFullSongList()
        }
        binding.musicOpenFullListCard.setOnClickListener {
            MusicHaptics.confirm(it)
            openFullSongList()
        }

        binding.musicSearchClear.setOnClickListener {
            binding.musicSearchInput.setText("")
            binding.musicSearchClear.isVisible = false
            applySectionVisibility()
            if (activeSection == "downloads") {
                showDownloadsTracks()
            } else if (activeSection == "discover") {
                onMoodSelected(selectedMood)
            }
        }

        binding.musicSearchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val q = binding.musicSearchInput.text?.toString().orEmpty().trim()
                if (q.isNotBlank()) runSearch(q)
                true
            } else {
                false
            }
        }

        binding.musicSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString().orEmpty().trim()
                binding.musicSearchClear.isVisible = q.isNotEmpty()
                applySectionVisibility()
                searchJob?.cancel()
                if (q.length >= 2) {
                    searchJob = viewLifecycleOwner.lifecycleScope.launch {
                        delay(420L)
                        runSearch(q)
                    }
                } else if (q.isEmpty() && activeSection == "discover") {
                    onMoodSelected(selectedMood)
                }
            }
        })
    }

    private fun playRandomPlaylistMix() {
        val ctx = context ?: return
        val cols = homeFeed?.let { (it.charts + it.playlists + it.newAlbums).distinctBy { c -> c.id } }.orEmpty()
        binding.musicProgress.isVisible = true
        viewLifecycleOwner.lifecycleScope.launch {
            if (cols.isNotEmpty()) {
                val pick = cols.random()
                val tracks = MusicRepository.fetchCollectionTracks(pick.id, pick.type).shuffled()
                if (!isAdded || _binding == null) return@launch
                binding.musicProgress.isVisible = false
                if (tracks.isNotEmpty()) {
                    MusicPlayerController.playQueue(ctx, tracks, 0)
                    NowPlayingSheet.show(ctx, viewLifecycleOwner)
                    return@launch
                }
            }
            val pool = visibleTracks.ifEmpty {
                MusicRepository.searchTracks(listOf("Bollywood Party", "Arijit Singh Hits", "Punjabi Top 20", "Hindi Lofi").random())
            }.shuffled()
            if (!isAdded || _binding == null) return@launch
            binding.musicProgress.isVisible = false
            if (pool.isNotEmpty()) {
                MusicPlayerController.playQueue(ctx, pool, 0)
                NowPlayingSheet.show(ctx, viewLifecycleOwner)
            } else {
                Toast.makeText(ctx, "Koi playlist load nahi ho paayi", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupConsoleAndThemeToggle() {
        binding.btnThemeToggle.setOnClickListener { v ->
            MusicHaptics.confirm(v)
            val ctx = context ?: return@setOnClickListener
            MusicThemeManager.toggleNothingDarkLight(ctx)
            themeAdaptersDirty = true
            applyThemeStyles()
            setupPlatformSwitcher()
            setupCategoryPills()
            setupSourcePills()
            setupChips()
            setupDiscoverGenresGrid()
            if (visibleTracks.size >= 4) setupQuickDialGrid(visibleTracks)
            heroAdapter.notifyDataSetChanged()
            artistAdapter.notifyDataSetChanged()
            collectionAdapter.notifyDataSetChanged()
            videoAdapter.notifyDataSetChanged()
            trackAdapter.notifyDataSetChanged()
            (activity as? MainActivity)?.applyThemeChrome()
        }
        binding.musicConsolePrev.setOnClickListener {
            MusicHaptics.click(it)
            MusicPlayerController.skipPrevious()
        }
        binding.musicConsolePlayPause.setOnClickListener {
            MusicHaptics.click(it)
            MusicPlayerController.togglePlayPause()
        }
        binding.musicConsoleNext.setOnClickListener {
            MusicHaptics.click(it)
            MusicPlayerController.skipNext()
        }
        binding.musicHomeConsoleCard.setOnClickListener {
            val act = activity ?: return@setOnClickListener
            if (MusicPlayerController.state.value.currentTrack != null) {
                MusicHaptics.tick(it)
                NowPlayingSheet.show(act, act)
            }
        }
    }

    private fun observePlayerState() {
        viewLifecycleOwner.lifecycleScope.launch {
            MusicPlayerController.state.collectLatest { st ->
                if (_binding != null) {
                    val tr = st.currentTrack
                    val ctx = context
                    val theme = if (ctx != null) MusicThemeManager.current(ctx) else null
                    binding.musicConsoleTrackTitle.text = tr?.let { "${it.title} — ${it.artist}" } ?: "Tap any track to spin"
                    binding.musicConsoleStatus.text = if (st.isPlaying) {
                        "LIVE // ${tr?.sourceTag?.uppercase() ?: "320KBPS"}"
                    } else {
                        "ORVI // CONSOLE"
                    }
                    binding.musicConsolePlayPause.setImageResource(
                        if (st.isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow_solid
                    )
                    if (theme != null) {
                        binding.musicConsoleLed.background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(if (st.isPlaying) Color.parseColor("#D71921") else theme.mutedTextColor)
                        }
                    }
                    tr?.let {
                        binding.musicHomeDotWidget.seedFromTrackKey(it.id + it.title)
                        if (it.id != lastPersonalizedTrackId) {
                            lastPersonalizedTrackId = it.id
                            refreshRecentListeningStrip()
                            setupChips()
                            prioritizeArtistsForTaste()
                            if (activeSection == "discover" && !inlineDetailActive && (selectedMood == "Trending" || selectedMood == "For You")) {
                                applyPersonalizedTasteBoost(showImmediately = false)
                            }
                        }
                    }
                    binding.musicHomeDotWidget.isPlayingActive = st.isPlaying
                }
                if (_binding != null && ::trackAdapter.isInitialized) {
                    trackAdapter.updatePlaybackMeta(
                        trackId = st.currentTrack?.id.orEmpty(),
                        playing = st.isPlaying,
                        liked = st.likedIds
                    )
                }
            }
        }
    }

    private fun loadInitialFeed(forceRefresh: Boolean = false) {
        if (homeFeed == null || forceRefresh) {
            binding.musicSkeletonWrap.isVisible = activeSection == "discover"
            binding.musicProgress.isVisible = activeSection != "discover"
        }
        binding.musicEmptyText.isVisible = false
        viewLifecycleOwner.lifecycleScope.launch {
            val artists = MusicRepository.fetchPopularArtists()
            if (_binding != null && artists.isNotEmpty()) {
                cachedArtistsList = artists
                prioritizeArtistsForTaste()
            }
            var feed = MusicRepository.fetchHomeFeed(forceRefresh = forceRefresh)
            val ctx = context
            if (ctx != null) {
                val langs = MusicThemeManager.getMusicLanguages(ctx).filter { it != "all" }
                if (langs.isNotEmpty()) {
                    val langTracks = langs.take(3).flatMap { lang ->
                        MusicRepository.searchTracks("$lang trending hits 2026", 12, MusicSourceFilter.ALL)
                    }.distinctBy { it.id }
                    val cleanLangTracks = MusicRepository.filterTracksBySelectedLanguages(ctx, langTracks)
                    if (cleanLangTracks.isNotEmpty()) {
                        feed = feed.copy(
                            trendingTracks = cleanLangTracks,
                            appleChartsTracks = MusicRepository.filterTracksBySelectedLanguages(ctx, feed.appleChartsTracks),
                            spotifyTracks = MusicRepository.filterTracksBySelectedLanguages(ctx, feed.spotifyTracks)
                        )
                    }
                }
            }
            val videos = MusicRepository.fetchMusicVideos(forceRefresh = forceRefresh)
            if (_binding == null) return@launch
            homeFeed = feed
            homeVideos = videos
            videoAdapter.update(videos)
            setupDiscoverGenresGrid()
            binding.musicSkeletonWrap.isVisible = false
            binding.musicProgress.isVisible = false
            refreshRecentListeningStrip()

            refreshCollectionCardsForPlatform()

            when (activeSection) {
                "library" -> showLibraryContent()
                "downloads" -> showDownloadsTracks()
                "settings" -> applySectionVisibility()
                else -> if (binding.musicSearchInput.text.isNullOrBlank()) onMoodSelected(selectedMood)
            }
            applySectionVisibility()
        }
    }

    private fun loadNextEndlessBatch() {
        if (isLoadingMore || !isAdded || _binding == null) return
        if (visibleTracks.size >= 180) return
        isLoadingMore = true
        binding.musicEndlessProgress.isVisible = true
        val query = endlessQueries[endlessPage % endlessQueries.size]
        endlessPage++
        viewLifecycleOwner.lifecycleScope.launch {
            val extra = MusicRepository.searchTracks(query, limit = 16, filter = sourceFilter)
            if (_binding == null) return@launch
            isLoadingMore = false
            binding.musicEndlessProgress.isVisible = false
            if (extra.isNotEmpty()) {
                val existingIds = visibleTracks.map { it.id }.toHashSet()
                val fresh = extra.filter { it.id !in existingIds }
                if (fresh.isNotEmpty()) {
                    visibleTracks = visibleTracks + fresh
                    trackAdapter.update(visibleTracks)
                }
            }
        }
    }

    private fun deleteOfflineSong(track: MusicTrack) {
        val rawId = track.id.removePrefix("offline_")
        OfflineDownloadManager.cancelOrDelete(requireContext(), rawId)
        showDownloadsTracks()
    }

    private var searchArtistsList: List<MusicArtist> = emptyList()

    fun openArtistByName(name: String, imageUrl: String = "") {
        val ctx = context ?: return
        ArtistProfileActivity.launchByName(ctx, name, imageUrl)
    }

    private fun openArtistSheet(artist: MusicArtist) {
        val ctx = context ?: return
        ArtistProfileActivity.launch(ctx, artist)
    }

    private fun showMusicHubSheet() {
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        val dialog = BottomSheetDialog(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val r = 24f * dp
            background = GradientDrawable().apply {
                setColor(MusicThemeManager.modalColor(theme))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setStroke((1f * dp).toInt().coerceAtLeast(1), theme.strokeColor)
            }
            setPadding((20 * dp).toInt(), (14 * dp).toInt(), (20 * dp).toInt(), (28 * dp).toInt())
        }
        root.addView(View(ctx).apply {
            background = MusicThemeManager.pillDrawable(ColorUtils.setAlphaComponent(theme.primaryTextColor, 72), Color.TRANSPARENT, 3f, dp)
            layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (4 * dp).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * dp).toInt()
            }
        })

        val likedCount = MusicPlayerController.getLikedTracks(ctx).size
        val recentCount = MusicPlayerController.getRecentTracks(ctx).size
        val plCount = MusicLibraryStore.getPlaylists(ctx).size
        val offlineCount = OfflineDownloadManager.ensureLoaded(ctx).count { it.isAudio && it.status == DownloadStatus.COMPLETED }

        // Echo-style Listening Recap Banner
        val wrappedCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = MusicThemeManager.cardDrawable(theme, 20f, dp, highlighted = true)
            setPadding((16 * dp).toInt(), (14 * dp).toInt(), (16 * dp).toInt(), (14 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * dp).toInt() }
        }
        wrappedCard.addView(TextView(ctx).apply {
            text = "ORVI • 2026 RECAP"
            textSize = 10.5f
            letterSpacing = 0.08f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.accentColor)
        })
        wrappedCard.addView(TextView(ctx).apply {
            text = "$likedCount Liked • $recentCount Played • $plCount Playlists"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (4 * dp).toInt(), 0, (2 * dp).toInt())
        })
        wrappedCard.addView(TextView(ctx).apply {
            text = "$offlineCount Offline Saved Songs • Lossless DSP Ready"
            textSize = 12f
            setTextColor(theme.mutedTextColor)
        })
        root.addView(wrappedCard)

        val hubCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = MusicThemeManager.cardDrawable(theme, 20f, dp)
        }
        val items = listOf(
            "Audio Lab & Equalizer" to { MusicAudioFx.showSheet(ctx) },
            "Appearance & Liquid Glass" to {
                settingsCategory = "appearance"
                (activity as? MainActivity)?.openMusicSettingsSection()
            },
            "Import Local MP3 / FLAC" to { localAudioPicker.launch(arrayOf("audio/*")) },
            "Switch to Cinema 4K Mode" to { (activity as? MainActivity)?.toggleAppMode() },
            "Music Settings (v2.0.2)" to {
                settingsCategory = "all"
                (activity as? MainActivity)?.openMusicSettingsSection()
            }
        )
        items.forEachIndexed { idx, (label, act) ->
            hubCard.addView(TextView(ctx).apply {
                text = label
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.primaryTextColor)
                setPadding((16 * dp).toInt(), (14 * dp).toInt(), (16 * dp).toInt(), (14 * dp).toInt())
                setOnClickListener {
                    MusicHaptics.tick(it)
                    dialog.dismiss()
                    act()
                }
            })
            if (idx < items.lastIndex) {
                hubCard.addView(View(ctx).apply {
                    setBackgroundColor(ColorUtils.setAlphaComponent(theme.strokeColor, 140))
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (1 * dp).toInt().coerceAtLeast(1)).apply {
                        marginStart = (16 * dp).toInt()
                        marginEnd = (16 * dp).toInt()
                    }
                })
            }
        }
        root.addView(hubCard)
        dialog.setContentView(root)
        dialog.show()
    }

    private fun showDownloadsTracks() {
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        val allAudio = OfflineDownloadManager.ensureLoaded(ctx).filter { it.isAudio }
        val completed = allAudio.filter { it.status == DownloadStatus.COMPLETED && it.localPath.isNotBlank() }
        val active = allAudio.filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }
        val failed = allAudio.filter { it.status == DownloadStatus.FAILED }

        val usedBytes = completed.sumOf { item ->
            runCatching { File(item.localPath).length() }.getOrDefault(item.totalBytes.coerceAtLeast(item.bytesDownloaded))
        }
        val freeBytes = runCatching {
            val stat = StatFs(ctx.filesDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
        binding.musicDlStorageSub.text = "${completed.size} offline songs • ${Formatter.formatShortFileSize(ctx, usedBytes)} used • ${Formatter.formatShortFileSize(ctx, freeBytes)} free"

        // Render live queue / failed items card list
        binding.musicDlQueueWrap.removeAllViews()
        val queueToRender = when (downloadsTab) {
            "active" -> active
            "failed" -> failed
            "completed" -> emptyList()
            else -> active + failed
        }
        binding.musicDlQueueWrap.isVisible = queueToRender.isNotEmpty()
        queueToRender.forEach { item ->
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = MusicThemeManager.cardDrawable(theme, 16f, dp)
                setPadding((14 * dp).toInt(), (11 * dp).toInt(), (14 * dp).toInt(), (11 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
            }
            val top = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(ctx).apply {
                text = item.title
                textSize = 13.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.primaryTextColor)
            })
            val statusSub = if (item.status == DownloadStatus.FAILED) {
                "Failed: ${item.errorMessage.ifBlank { "Network error" }}"
            } else {
                val dlSize = Formatter.formatShortFileSize(ctx, item.bytesDownloaded)
                val totSize = if (item.totalBytes > 0) " / ${Formatter.formatShortFileSize(ctx, item.totalBytes)}" else ""
                "${item.progress}% • $dlSize$totSize"
            }
            textCol.addView(TextView(ctx).apply {
                text = statusSub
                textSize = 11.5f
                setTextColor(if (item.status == DownloadStatus.FAILED) Color.parseColor("#EF4444") else theme.mutedTextColor)
            })
            top.addView(textCol)
            if (item.status == DownloadStatus.FAILED) {
                top.addView(TextView(ctx).apply {
                    text = "Retry"
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    background = MusicThemeManager.ctaDrawable(theme, 12f, dp)
                    setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = (6 * dp).toInt()
                    }
                    setOnClickListener {
                        viewLifecycleOwner.lifecycleScope.launch {
                            val match = MusicRepository.searchTracks("${item.title} ${item.showTitle}", limit = 1).firstOrNull()
                            if (match != null) downloadSong(match)
                        }
                    }
                })
            }
            top.addView(TextView(ctx).apply {
                text = if (item.status == DownloadStatus.FAILED) "Delete" else "Cancel"
                textSize = 11.5f
                setTextColor(Color.parseColor("#EF4444"))
                setPadding((8 * dp).toInt(), (5 * dp).toInt(), (8 * dp).toInt(), (5 * dp).toInt())
                setOnClickListener { OfflineDownloadManager.cancelOrDelete(ctx, item.id) }
            })
            card.addView(top)
            if (item.status != DownloadStatus.FAILED) {
                card.addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    progress = item.progress.coerceIn(0, 100)
                    progressTintList = ColorStateList.valueOf(theme.accentColor)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (4 * dp).toInt()
                    ).apply { topMargin = (8 * dp).toInt() }
                })
            }
            binding.musicDlQueueWrap.addView(card)
        }

        val isLocalTab = downloadsTab == "local"
        val ctaText = MusicThemeManager.ctaTextColor(theme)
        binding.musicDlSegVault.background = if (!isLocalTab) MusicThemeManager.ctaDrawable(theme, 18f, dp) else null
        binding.musicDlSegVault.setTextColor(if (!isLocalTab) ctaText else theme.primaryTextColor)
        binding.musicDlSegLocal.background = if (isLocalTab) MusicThemeManager.ctaDrawable(theme, 18f, dp) else null
        binding.musicDlSegLocal.setTextColor(if (isLocalTab) ctaText else theme.primaryTextColor)

        val tracksToShow = when (downloadsTab) {
            "active" -> emptyList()
            "failed" -> emptyList()
            "local" -> cachedDeviceAudio
            else -> completed.map { item ->
                MusicTrack(
                    id = "offline_${item.id}",
                    title = item.title,
                    artist = item.showTitle.ifBlank { "Offline Audio" },
                    album = "Saved Offline",
                    imageUrl = item.posterUrl,
                    localUri = item.localPath,
                    sourceTag = "OFFLINE"
                )
            }
        }
        binding.musicTracksTitle.text = when (downloadsTab) {
            "active" -> "Active Downloads (${active.size})"
            "failed" -> "Failed Downloads (${failed.size})"
            "local" -> "Device Audio (${cachedDeviceAudio.size})"
            else -> "Completed Offline Audio (${completed.size})"
        }
        showTracks(tracksToShow)
    }

    private fun fetchDeviceAudioTracks() {
        val ctx = context ?: return
        if (!hasAudioPermission(ctx)) return
        viewLifecycleOwner.lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) {
                val list = mutableListOf<MusicTrack>()
                val uri = android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                val proj = arrayOf(
                    android.provider.MediaStore.Audio.Media._ID,
                    android.provider.MediaStore.Audio.Media.TITLE,
                    android.provider.MediaStore.Audio.Media.ARTIST,
                    android.provider.MediaStore.Audio.Media.ALBUM,
                    android.provider.MediaStore.Audio.Media.DURATION,
                    android.provider.MediaStore.Audio.Media.ALBUM_ID
                )
                val sel = "${android.provider.MediaStore.Audio.Media.IS_MUSIC} != 0"
                val sort = "${android.provider.MediaStore.Audio.Media.DATE_ADDED} DESC"
                runCatching {
                    ctx.contentResolver.query(uri, proj, sel, null, sort)?.use { c ->
                        val idCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media._ID)
                        val titleCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.TITLE)
                        val artistCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.ARTIST)
                        val albumCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.ALBUM)
                        val durCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.DURATION)
                        val albumIdCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.ALBUM_ID)
                        while (c.moveToNext()) {
                            val id = c.getLong(idCol)
                            val title = c.getString(titleCol).orEmpty().ifBlank { "Local Audio" }
                            val artist = c.getString(artistCol).orEmpty().takeIf { it != "<unknown>" }.orEmpty().ifBlank { "Device Artist" }
                            val album = c.getString(albumCol).orEmpty().ifBlank { "Device Storage" }
                            val durSec = (c.getLong(durCol) / 1000L).toInt().coerceAtLeast(0)
                            val albumId = c.getLong(albumIdCol)
                            val contentUri = android.content.ContentUris.withAppendedId(uri, id).toString()
                            val artUri = if (albumId > 0L) {
                                android.content.ContentUris.withAppendedId(
                                    android.net.Uri.parse("content://media/external/audio/albumart"),
                                    albumId
                                ).toString()
                            } else ""
                            list.add(
                                MusicTrack(
                                    id = "local_$id",
                                    title = title,
                                    artist = artist,
                                    album = album,
                                    durationSec = durSec,
                                    imageUrl = artUri,
                                    localUri = contentUri,
                                    sourceTag = "DEVICE"
                                )
                            )
                        }
                    }
                }
                list
            }
            cachedDeviceAudio = found
            if (_binding != null && activeSection == "downloads" && downloadsTab == "local") {
                showDownloadsTracks()
            }
        }
    }

    private fun onMoodSelected(mood: String) {
        if (!isAdded || _binding == null) return
        if (homeCategory == "videos") {
            binding.musicTracksTitle.text = "Music Videos"
            val q = if (mood == "Trending") "Top Official Music Videos India 2026" else "$mood official music video"
            viewLifecycleOwner.lifecycleScope.launch {
                val vids = MusicRepository.fetchMusicVideos(q)
                if (_binding != null && activeSection == "discover" && homeCategory == "videos") {
                    showTracks(vids)
                }
            }
            return
        }
        if (sourceFilter == MusicSourceFilter.SPOTIFY) {
            val plSpec = when (mood) {
                "Hot Hits Hindi" -> "37i9dQZF1DX0XUfTFmNBRM"
                "Top 50 India" -> "37i9dQZEVXbLZ52XmnySJg"
                "Punjabi 101" -> "37i9dQZF1DX5cZuAHLNjGz"
                "Bollywood Mush" -> "37i9dQZF1DXdpQPPZq3F7n"
                "Trending Now India" -> "37i9dQZF1DXbVhgADFy3im"
                "Indie India" -> "37i9dQZF1DX5q67ZpWyRrZ"
                "Global Top 50" -> "37i9dQZEVXbMDoHDwVN2tF"
                "Chill Hits" -> "37i9dQZF1DX4WYpdgoIcn6"
                "Mood Booster" -> "37i9dQZF1DX3rxVfibe1L0"
                "Lo-Fi Beats" -> "37i9dQZF1DWWQRwui0ExPn"
                "New Music Hindi" -> "37i9dQZF1DXd8cOUiye1o2"
                else -> ""
            }
            if (plSpec.isNotBlank()) {
                binding.musicTracksTitle.text = "Spotify • $mood"
                binding.musicProgress.isVisible = true
                viewLifecycleOwner.lifecycleScope.launch {
                    val tracks = withContext(Dispatchers.IO) {
                        val sp = SpotifySource.fetchPlaylistTracks(plSpec).second
                        if (sp.isNotEmpty()) sp else MusicRepository.searchTracks(mood, 20, MusicSourceFilter.SPOTIFY)
                    }
                    if (_binding != null && activeSection == "discover" && sourceFilter == MusicSourceFilter.SPOTIFY) {
                        binding.musicProgress.isVisible = false
                        showTracks(tracks)
                    }
                }
                return
            }
        }
        when (mood) {
            "For You" -> {
                val ctx = context ?: return
                val taste = MusicRepository.analyzeListeningTaste(
                    MusicPlayerController.getRecentTracks(ctx),
                    MusicPlayerController.getLikedTracks(ctx)
                )
                binding.musicTracksTitle.text = if (taste != null && taste.topArtists.isNotEmpty()) {
                    "For You • Inspired by ${taste.topArtists.first()}"
                } else {
                    "Made For Your Taste"
                }
                val base = when (sourceFilter) {
                    MusicSourceFilter.JIOSAAVN -> homeFeed?.trendingTracks.orEmpty()
                    MusicSourceFilter.SPOTIFY -> homeFeed?.spotifyTracks.orEmpty()
                    else -> emptyList()
                }
                showTracks(base)
                applyPersonalizedTasteBoost(showImmediately = true)
            }
            "Trending" -> {
                val ctx = context
                val taste = if (ctx != null) {
                    MusicRepository.analyzeListeningTaste(
                        MusicPlayerController.getRecentTracks(ctx),
                        MusicPlayerController.getLikedTracks(ctx)
                    )
                } else null
                binding.musicTracksTitle.text = when {
                    taste != null && taste.topArtists.isNotEmpty() -> "Picked For You • ${taste.topArtists.first()}"
                    sourceFilter == MusicSourceFilter.YOUTUBE -> "YouTube Quick Picks"
                    sourceFilter == MusicSourceFilter.SPOTIFY -> "Spotify Charts & Top Hits"
                    else -> "JioSaavn Quick Picks"
                }
                val trending = when (sourceFilter) {
                    MusicSourceFilter.JIOSAAVN -> homeFeed?.trendingTracks.orEmpty()
                    MusicSourceFilter.SPOTIFY -> homeFeed?.spotifyTracks.orEmpty()
                    else -> emptyList()
                }
                if (trending.isNotEmpty()) {
                    showTracks(trending)
                    if (taste != null) applyPersonalizedTasteBoost(showImmediately = false)
                } else {
                    val q = when {
                        taste != null && taste.topArtists.isNotEmpty() -> "${taste.topArtists.first()} top hits"
                        sourceFilter == MusicSourceFilter.YOUTUBE -> "Top Hindi English Songs 2026"
                        sourceFilter == MusicSourceFilter.SPOTIFY -> "https://open.spotify.com/playlist/37i9dQZF1DX0XUfTFmNBRM"
                        else -> "Trending Bollywood Hits"
                    }
                    val lbl = when {
                        taste != null && taste.topArtists.isNotEmpty() -> "Picked For You • ${taste.topArtists.first()}"
                        sourceFilter == MusicSourceFilter.YOUTUBE -> "YouTube Music Trending"
                        sourceFilter == MusicSourceFilter.SPOTIFY -> "Spotify Top Charts"
                        else -> "JioSaavn Trending"
                    }
                    runSearch(q, updateTitle = lbl)
                }
            }
            "Apple Top 25" -> {
                binding.musicTracksTitle.text = "Apple Music • Top 25 India"
                val apple = homeFeed?.appleChartsTracks.orEmpty()
                if (apple.isNotEmpty()) {
                    showTracks(apple)
                } else {
                    runSearch("Top Hindi English Hits 2026", updateTitle = "Apple Music Top 25", forceFilter = MusicSourceFilter.APPLE_MUSIC)
                }
            }
            "Audius Indie" -> {
                binding.musicTracksTitle.text = "Audius Open Audio"
                val au = homeFeed?.audiusTrending.orEmpty()
                if (au.isNotEmpty()) {
                    showTracks(au)
                } else {
                    runSearch("Electronic Lofi Indie", updateTitle = "Audius Trending", forceFilter = MusicSourceFilter.AUDIUS)
                }
            }
            "YouTube Hits" -> {
                runSearch("Top Hindi English Songs 2026", updateTitle = "YouTube Music Hits", forceFilter = MusicSourceFilter.YOUTUBE)
            }
            else -> {
                runSearch("$mood Songs Mix", updateTitle = mood)
            }
        }
    }

    private fun runSearch(
        query: String,
        updateTitle: String = "Results for \"$query\"",
        forceFilter: MusicSourceFilter? = null
    ) {
        val gen = ++searchGeneration
        binding.musicTracksTitle.text = updateTitle
        binding.musicProgress.isVisible = true
        binding.musicEmptyText.isVisible = false
        applySectionVisibility()
        viewLifecycleOwner.lifecycleScope.launch {
            val ctx = context ?: return@launch
            val artistsDeferred = if (activeSection == "search") {
                viewLifecycleOwner.lifecycleScope.launch {
                    val foundArtists = MusicRepository.searchArtists(query, 8)
                    if (_binding != null && gen == searchGeneration && activeSection == "search") {
                        searchArtistsList = foundArtists
                        if (foundArtists.isNotEmpty()) {
                            artistAdapter.update(foundArtists)
                        }
                        applySectionVisibility()
                    }
                }
                true
            } else {
                searchArtistsList = emptyList()
                false
            }
            val res = if (activeSection == "search" && searchCategory == "videos") {
                MusicRepository.fetchMusicVideos(query)
            } else if (activeSection == "search" && searchCategory == "artists") {
                MusicRepository.searchTracks(query, filter = forceFilter ?: sourceFilter)
            } else {
                MusicRepository.searchTracks(query, filter = forceFilter ?: sourceFilter)
            }
            if (_binding == null || gen != searchGeneration) return@launch
            binding.musicProgress.isVisible = false
            if (activeSection == "search" && res.isNotEmpty() && query.length >= 2) {
                MusicLibraryStore.addSearchQuery(ctx, query)
                setupSearchDiscoveryChips()
            }
            if (artistsDeferred && searchArtistsList.isEmpty()) {
                val derivedArtists = res.mapNotNull { tr ->
                    val n = tr.artist.substringBefore(",").trim()
                    if (n.isBlank() || n.equals("Unknown", true) || n.equals("YouTube", true)) null
                    else MusicArtist(id = n, name = n, imageUrl = tr.imageUrl)
                }.distinctBy { it.name.lowercase() }.take(8)
                if (derivedArtists.isNotEmpty()) {
                    searchArtistsList = derivedArtists
                    artistAdapter.update(derivedArtists)
                }
            }
            showTracks(res)
            applySectionVisibility()
        }
    }

    private fun showLanguagePickerDialog(isFirstLaunch: Boolean) {
        val ctx = context ?: return
        DotWaveDialogs.showMultiChoiceDialog(
            ctx = ctx,
            title = if (isFirstLaunch) "Welcome to Orvi" else "Music Languages",
            subtitle = "Select one or more languages (e.g. Hindi + English)",
            options = MusicThemeManager.musicLanguages.map { (id, name, desc) ->
                DotWaveDialogs.ChoiceOption(id, name, desc)
            },
            selectedIds = MusicThemeManager.getMusicLanguages(ctx),
            cancelable = !isFirstLaunch
        ) { picked ->
            MusicThemeManager.setMusicLanguages(ctx, picked)
            if (activeSection == "settings") setupMusicSettingsUi()
            loadInitialFeed(forceRefresh = true)
        }
    }

    private var endlessShelfIndex = 0
    private var loadingEndlessShelf = false

    private fun renderEndlessHomeShelves(tracks: List<MusicTrack>) {
        val ctx = context ?: return
        if (_binding == null) return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        val wrap = binding.musicEndlessShelvesWrap
        wrap.removeAllViews()
        endlessShelfIndex = 0

        if (tracks.isEmpty()) return

        addHorizontalTracksShelf(wrap, "TRENDING NOW • HORIZONTAL MIX", tracks.take(12), theme, dp)

        val albums = homeFeed?.newAlbums.orEmpty().take(12)
        if (albums.isNotEmpty()) {
            addHorizontalCollectionsShelf(wrap, "FRESH RELEASES & ALBUMS", albums, theme, dp)
        }

        addMoodBentoShelf(wrap, theme, dp)

        val recentSearch = MusicLibraryStore.searchHistory.value.firstOrNull()?.trim().orEmpty()
        if (recentSearch.isNotBlank()) {
            viewLifecycleOwner.lifecycleScope.launch {
                val matched = MusicRepository.searchTracks(recentSearch, 12, MusicSourceFilter.ALL)
                if (_binding != null && activeSection == "discover" && !inlineDetailActive && matched.isNotEmpty()) {
                    addHorizontalTracksShelf(wrap, "BECAUSE YOU SEARCHED • ${recentSearch.uppercase()}", matched, theme, dp)
                }
            }
        }
    }

    private fun addHorizontalTracksShelf(
        wrap: LinearLayout,
        title: String,
        items: List<MusicTrack>,
        theme: MusicTheme,
        dp: Float
    ) {
        val ctx = context ?: return
        wrap.addView(TextView(ctx).apply {
            text = title
            textSize = 13f
            letterSpacing = 0.06f
            typeface = if (theme.isNothingMono) Typeface.MONOSPACE else Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (6 * dp).toInt(), 0, (10 * dp).toInt())
        })
        val scroll = android.widget.HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * dp).toInt() }
        }
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEachIndexed { idx, tr ->
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = if (theme.isNothingMono) {
                    MusicThemeManager.dotCardDrawable(theme, 16f, dp)
                } else {
                    MusicThemeManager.cardDrawable(theme, 16f, dp)
                }
                setPadding((8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams((132 * dp).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (idx < items.lastIndex) marginEnd = (10 * dp).toInt()
                }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    val exactIdx = items.indexOfFirst { item -> item.id == tr.id }.let { i -> if (i >= 0) i else idx }
                    MusicPlayerController.playQueue(ctx, items, exactIdx)
                    NowPlayingSheet.show(ctx, viewLifecycleOwner)
                }
            }
            val artCard = com.google.android.material.card.MaterialCardView(ctx).apply {
                radius = if (theme.isNothingMono) 10f * dp else 14f * dp
                cardElevation = 0f
                strokeWidth = 0
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (116 * dp).toInt())
            }
            val artIv = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                load(tr.imageUrl) {
                    crossfade(true)
                    placeholder(R.drawable.ic_music)
                    error(R.drawable.ic_music)
                }
            }
            artCard.addView(artIv)
            card.addView(artCard)
            card.addView(TextView(ctx).apply {
                text = tr.title
                textSize = 12.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.primaryTextColor)
                setPadding(0, (8 * dp).toInt(), 0, 0)
            })
            card.addView(TextView(ctx).apply {
                text = tr.artist
                textSize = 11f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(theme.mutedTextColor)
            })
            row.addView(card)
        }
        scroll.addView(row)
        wrap.addView(scroll)
    }

    private fun addHorizontalCollectionsShelf(
        wrap: LinearLayout,
        title: String,
        items: List<MusicCollection>,
        theme: MusicTheme,
        dp: Float
    ) {
        val ctx = context ?: return
        wrap.addView(TextView(ctx).apply {
            text = title
            textSize = 13f
            letterSpacing = 0.06f
            typeface = if (theme.isNothingMono) Typeface.MONOSPACE else Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (4 * dp).toInt(), 0, (10 * dp).toInt())
        })
        val scroll = android.widget.HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * dp).toInt() }
        }
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEachIndexed { idx, col ->
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = MusicThemeManager.cardDrawable(theme, 16f, dp)
                setPadding((8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams((132 * dp).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (idx < items.lastIndex) marginEnd = (10 * dp).toInt()
                }
                setOnClickListener {
                    MusicHaptics.tick(it)
                    openCollectionSheet(col)
                }
            }
            val artCard = com.google.android.material.card.MaterialCardView(ctx).apply {
                radius = if (theme.isNothingMono) 10f * dp else 14f * dp
                cardElevation = 0f
                strokeWidth = 0
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (116 * dp).toInt())
            }
            val artIv = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                load(col.imageUrl) {
                    crossfade(true)
                    placeholder(R.drawable.ic_music)
                    error(R.drawable.ic_music)
                }
            }
            artCard.addView(artIv)
            card.addView(artCard)
            card.addView(TextView(ctx).apply {
                text = col.title
                textSize = 12.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.primaryTextColor)
                setPadding(0, (8 * dp).toInt(), 0, 0)
            })
            card.addView(TextView(ctx).apply {
                text = col.subtitle.ifBlank { col.type.uppercase() }
                textSize = 11f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(theme.mutedTextColor)
            })
            row.addView(card)
        }
        scroll.addView(row)
        wrap.addView(scroll)
    }

    private fun addMoodBentoShelf(wrap: LinearLayout, theme: MusicTheme, dp: Float) {
        val ctx = context ?: return
        wrap.addView(TextView(ctx).apply {
            text = "BROWSE BY MOOD & VIBE"
            textSize = 13f
            letterSpacing = 0.06f
            typeface = if (theme.isNothingMono) Typeface.MONOSPACE else Typeface.DEFAULT_BOLD
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(theme.primaryTextColor)
            setPadding(0, (4 * dp).toInt(), 0, (10 * dp).toInt())
        })
        discoverGenres.take(6).chunked(2).forEach { pair ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * dp).toInt() }
            }
            pair.forEachIndexed { idx, g ->
                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((14 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt())
                    background = if (theme.isNothingMono) {
                        MusicThemeManager.dotCardDrawable(theme, 16f, dp)
                    } else {
                        GradientDrawable(
                            GradientDrawable.Orientation.TL_BR,
                            intArrayOf(Color.parseColor(g.startHex), Color.parseColor(g.endHex))
                        ).apply { cornerRadius = 16f * dp }
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx == 0) marginEnd = (10 * dp).toInt()
                    }
                    setOnClickListener {
                        MusicHaptics.confirm(it)
                        val lang = MusicThemeManager.getMusicLanguage(ctx)
                        val q = if (lang == "all") g.query else "$lang ${g.title} hits"
                        viewLifecycleOwner.lifecycleScope.launch {
                            val res = MusicRepository.searchTracks(q, 20, MusicSourceFilter.ALL)
                            if (res.isNotEmpty() && isAdded) {
                                MusicPlayerController.playQueue(ctx, res, 0)
                                NowPlayingSheet.show(ctx, viewLifecycleOwner)
                            }
                        }
                    }
                }
                if (theme.isNothingMono) {
                    card.addView(View(ctx).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(Color.parseColor(g.startHex))
                        }
                        layoutParams = LinearLayout.LayoutParams((10 * dp).toInt(), (10 * dp).toInt()).apply {
                            marginEnd = (10 * dp).toInt()
                        }
                    })
                }
                card.addView(TextView(ctx).apply {
                    text = g.title
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (theme.isNothingMono) theme.primaryTextColor else Color.WHITE)
                })
                row.addView(card)
            }
            wrap.addView(row)
        }
    }

    private fun loadNextEndlessHomeShelf() {
        val ctx = context ?: return
        if (loadingEndlessShelf || _binding == null) return
        val langs = MusicThemeManager.getMusicLanguages(ctx).filter { it != "all" }
        val langPrefix = if (langs.isEmpty()) "" else "${langs[endlessShelfIndex % langs.size]} "
        val shelfSpecs = listOf(
            "LATE NIGHT LO-FI" to "${langPrefix}lofi chill slowed reverb",
            "WORKOUT & BASS" to "${langPrefix}workout gym bass hits",
            "ROMANTIC ACOUSTIC" to "${langPrefix}romantic love songs",
            "90S RETRO GOLD" to "${langPrefix}90s retro classic hits",
            "PARTY ANTHEMS" to "${langPrefix}party dance club hits",
            "INDIE & UNPLUGGED" to "${langPrefix}indie acoustic unplugged"
        )
        if (endlessShelfIndex >= shelfSpecs.size) return
        loadingEndlessShelf = true
        binding.musicEndlessProgress.isVisible = true
        val (title, query) = shelfSpecs[endlessShelfIndex++]
        viewLifecycleOwner.lifecycleScope.launch {
            val res = MusicRepository.searchTracks(query, 12, MusicSourceFilter.ALL)
            if (_binding != null && activeSection == "discover" && !inlineDetailActive) {
                binding.musicEndlessProgress.isVisible = false
                if (res.isNotEmpty()) {
                    val theme = MusicThemeManager.current(ctx)
                    val dp = resources.displayMetrics.density
                    addHorizontalTracksShelf(binding.musicEndlessShelvesWrap, title, res, theme, dp)
                }
            }
            loadingEndlessShelf = false
        }
    }

    private fun showTracks(tracks: List<MusicTrack>) {
        visibleTracks = tracks
        val hasQuery = !binding.musicSearchInput.text.isNullOrBlank()
        val compactHomePreview = activeSection == "discover" && !inlineDetailActive && !hasQuery
        val displayed = if (compactHomePreview && tracks.size > 4) tracks.take(4) else tracks
        trackAdapter.update(displayed)
        if (!inlineDetailActive) {
            val feedPool = (homeFeed?.spotifyTracks.orEmpty() + homeFeed?.appleChartsTracks.orEmpty() + homeFeed?.trendingTracks.orEmpty())
                .filter { it.imageUrl.isNotBlank() }
                .distinctBy { it.id }
            val heroSlice = (if (feedPool.isNotEmpty()) feedPool else tracks.filter { it.imageUrl.isNotBlank() }.ifEmpty { tracks }).take(6)
            heroTracks = heroSlice
            heroAdapter.update(heroSlice)
            updateHeroDots(binding.musicHeroPager.currentItem.coerceIn(0, (heroSlice.size - 1).coerceAtLeast(0)), heroSlice.size)
        }
        if (compactHomePreview && homeCategory != "videos") {
            renderEndlessHomeShelves(tracks)
        }
        binding.musicEmptyText.isVisible = tracks.isEmpty() && activeSection != "settings"
        binding.musicPlayAllBtn.isVisible = tracks.isNotEmpty()
        if (compactHomePreview) {
            binding.musicTracksTitle.text = "Quick Picks"
            binding.musicOpenFullListTitle.text = "🎵 View Full Song List (${tracks.size}+ Songs)"
        } else if (inlineDetailActive && fullListMode) {
            binding.musicDetailSub.text = "${tracks.size} tracks • Mini-player active"
            binding.musicTracksTitle.text = "All Songs (${tracks.size})"
        }

        val lead = tracks.firstOrNull()
        if (lead != null && activeSection == "discover" && !inlineDetailActive) {
            binding.musicHeroWrap.isVisible = true
            binding.musicMixStrip.isVisible = true
            val taste = context?.let {
                MusicRepository.analyzeListeningTaste(
                    MusicPlayerController.getRecentTracks(it),
                    MusicPlayerController.getLikedTracks(it)
                )
            }
            binding.musicStripArt.load(lead.imageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_music)
                error(R.drawable.ic_music)
            }
            binding.musicStripSub.text = if (taste != null) {
                "MADE FOR YOU • ${taste.topMoodLabel.uppercase()}"
            } else {
                when (sourceFilter) {
                    MusicSourceFilter.YOUTUBE -> "YOUTUBE MUSIC • OFFICIAL MIXES"
                    MusicSourceFilter.SPOTIFY -> "SPOTIFY CHARTS • CURATED AUDIO"
                    else -> "JIOSAAVN HD • 320KBPS STREAM"
                }
            }
            binding.musicStripTitle.text = if (taste != null && taste.topArtists.isNotEmpty()) {
                "INSPIRED BY ${taste.topArtists.first().uppercase()}"
            } else {
                lead.title.uppercase()
            }
            setupQuickDialGrid(tracks)
        } else {
            binding.musicHeroWrap.isVisible = false
            binding.musicMixStrip.isVisible = false
            binding.musicQuickDialSection.isVisible = false
        }
        applySectionVisibility()
    }

    private fun setupQuickDialGrid(tracks: List<MusicTrack>) {
        if (_binding == null || tracks.size < 4) return
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicQuickDialGrid.removeAllViews()

        val picks = tracks.drop(1).ifEmpty { tracks }.take(4)
        picks.chunked(2).forEachIndexed { rowIdx, pair ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
                if (!MusicThemeManager.isReducedMotion(ctx)) {
                    alpha = 0f
                    translationY = 14f * dp
                    animate().alpha(1f).translationY(0f).setStartDelay(rowIdx * 55L).setDuration(260L).start()
                }
            }
            pair.forEachIndexed { idx, tr ->
                val globalIndex = tracks.indexOfFirst { it.id == tr.id }.coerceAtLeast(0)
                val tile = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = MusicThemeManager.cardDrawable(theme, 15f, dp)
                    setPadding((6 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx == 0) marginEnd = (8 * dp).toInt()
                    }
                    setOnClickListener { v ->
                        MusicHaptics.confirm(v)
                        if (!MusicThemeManager.isReducedMotion(ctx)) {
                            v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(70L).withEndAction {
                                v.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                            }.start()
                        }
                        MusicPlayerController.playQueue(ctx, tracks, globalIndex)
                        NowPlayingSheet.show(ctx, viewLifecycleOwner)
                    }
                }
                val thumbCard = com.google.android.material.card.MaterialCardView(ctx).apply {
                    radius = 10f * dp
                    cardElevation = 0f
                    strokeWidth = 0
                    layoutParams = LinearLayout.LayoutParams((44 * dp).toInt(), (44 * dp).toInt()).apply {
                        marginEnd = (10 * dp).toInt()
                    }
                }
                val iv = ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    load(tr.imageUrl) {
                        crossfade(true)
                        placeholder(R.drawable.ic_music)
                        error(R.drawable.ic_music)
                    }
                }
                thumbCard.addView(iv, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)

                val col = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(TextView(ctx).apply {
                    text = tr.title
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(theme.primaryTextColor)
                })
                col.addView(TextView(ctx).apply {
                    text = tr.artist
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    textSize = 10.5f
                    setTextColor(theme.mutedTextColor)
                })

                tile.addView(thumbCard)
                tile.addView(col)
                tile.addView(TextView(ctx).apply {
                    text = "▶"
                    textSize = 10f
                    setTextColor(theme.accentColor)
                    setPadding((6 * dp).toInt(), 0, (2 * dp).toInt(), 0)
                })
                row.addView(tile)
            }
            binding.musicQuickDialGrid.addView(row)
        }
    }

    private fun updateHeroDots(selectedPos: Int, total: Int) {
        if (_binding == null || total <= 1) {
            _binding?.musicHeroDots?.isVisible = false
            return
        }
        val ctx = context ?: return
        val theme = MusicThemeManager.current(ctx)
        val dp = resources.displayMetrics.density
        binding.musicHeroDots.isVisible = activeSection == "discover" && !inlineDetailActive && homeCategory != "videos"
        binding.musicHeroDots.removeAllViews()
        for (i in 0 until total) {
            val active = i == selectedPos
            binding.musicHeroDots.addView(View(ctx).apply {
                background = MusicThemeManager.pillDrawable(
                    if (active) theme.accentColor else ColorUtils.setAlphaComponent(theme.primaryTextColor, 68),
                    Color.TRANSPARENT,
                    4f,
                    dp
                )
                layoutParams = LinearLayout.LayoutParams(
                    ((if (active) 20 else 6) * dp).toInt(),
                    (6 * dp).toInt()
                ).apply {
                    marginStart = (3 * dp).toInt()
                    marginEnd = (3 * dp).toInt()
                }
            })
        }
    }

    private fun downloadSong(track: MusicTrack) {
        val ctx = requireContext()
        if (OfflineDownloadManager.isWifiOnlyBlocked(ctx)) {
            Toast.makeText(ctx, "Wi-Fi Only Downloads enabled in Music Settings", Toast.LENGTH_SHORT).show()
            return
        }
        val targetUrl = track.downloadTargetUrl()
        if (targetUrl.isBlank()) {
            Toast.makeText(ctx, "Audio URL ready nahi hai", Toast.LENGTH_SHORT).show()
            return
        }
        OfflineDownloadManager.enqueueDownload(
            context = ctx,
            title = track.title,
            showTitle = track.artist,
            posterUrl = track.imageUrl,
            streamUrl = targetUrl,
            referer = "",
            subtitles = emptyList(),
            isShort = false,
            isAudio = true
        )
        Toast.makeText(ctx, "Downloading '${track.title}'...", Toast.LENGTH_SHORT).show()
    }

    private fun openCollectionSheet(col: MusicCollection) {
        val dp = resources.displayMetrics.density
        inlineDetailActive = true
        detailIsArtist = false
        openedArtist = null
        openedUserPlaylistId = ""
        binding.musicDetailArtCard.radius = 18f * dp
        binding.musicDetailTag.text = when {
            col.type == "spotify_playlist" -> "SPOTIFY • EDITORIAL PLAYLIST"
            col.type == "editorial" -> "APPLE MUSIC • EDITORIAL PLAYLIST"
            col.type == "apple_album" -> "APPLE MUSIC • TOP ALBUM"
            else -> "CURATED PLAYLIST • ${col.type.uppercase()}"
        }
        binding.musicDetailTitle.text = col.title
        binding.musicDetailSub.text = "Loading tracks..."
        binding.musicTracksTitle.text = col.title
        binding.musicDetailSecondaryBtn.isVisible = true
        binding.musicDetailSecondaryBtn.text = "Download All"
        binding.musicDetailArt.load(col.imageUrl) {
            crossfade(true)
            placeholder(R.drawable.ic_music)
            error(R.drawable.ic_music)
        }
        visibleTracks = emptyList()
        trackAdapter.update(emptyList())
        binding.musicProgress.isVisible = true
        binding.musicEmptyText.isVisible = false
        applySectionVisibility()
        binding.musicScroll.post { binding.musicScroll.smoothScrollTo(0, 0) }

        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = MusicRepository.fetchCollectionTracks(col.id, col.type)
            if (_binding == null || !inlineDetailActive) return@launch
            binding.musicProgress.isVisible = false
            binding.musicDetailSub.text = if (loaded.isNotEmpty()) {
                "${loaded.size} tracks ready • Mini-player active"
            } else {
                "No tracks found in ${col.title}"
            }
            showTracks(loaded)
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && _binding != null) {
            applyMusicThemeEverywhere()
            updateHeaderForSection()
            if (activeSection == "downloads") {
                showDownloadsTracks()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            applyMusicThemeEverywhere()
        }
    }

    override fun onDestroyView() {
        searchJob?.cancel()
        _binding = null
        super.onDestroyView()
    }
}
