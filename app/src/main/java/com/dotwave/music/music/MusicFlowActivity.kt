package com.dotwave.music.music

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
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
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import coil.load
import com.dotwave.music.R
import com.dotwave.music.download.OfflineDownloadManager
import com.dotwave.music.utils.NetClient
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen Vertical Music Flow / Video Reel screen (Echo Music Flow pattern).
 * Swipes vertically across tracks; auto-renders portrait-cropped HD Music Video behind controls
 * once loaded while falling back smoothly to dynamic blurred artwork + synced lyrics.
 */
@OptIn(UnstableApi::class)
class MusicFlowActivity : AppCompatActivity() {

    private lateinit var pager: ViewPager2
    private lateinit var topOverlay: LinearLayout
    private lateinit var backBtn: ImageButton
    private lateinit var flowTitlePill: TextView
    private lateinit var scaleModePill: TextView
    private lateinit var qualityPill: TextView
    private lateinit var modeSegment: LinearLayout
    private lateinit var artModeBtn: TextView
    private lateinit var videoModeBtn: TextView
    private lateinit var currentTheme: MusicTheme

    private var tracks: MutableList<MusicTrack> = mutableListOf()
    private var videoEnabled: Boolean = true
    private var fullFrameMode: Boolean = true
    private var lastVideoWidth: Int = 0
    private var lastVideoHeight: Int = 0
    private var pendingSeekSyncedTrackId: String = ""
    private var showLyricsOverlay: Boolean = true
    private var activeVideoTrackId: String = ""
    private var activeReelVideoUrl: String = ""
    private var activeQualityHeight: Int = 0
    private var requestedVideoTrackId: String = ""
    private val triedVideoUrls = mutableSetOf<String>()
    private var currentReelScale: Float = 1.04f
    private var videoFrameRendered: Boolean = false
    private val flowHandler = Handler(Looper.getMainLooper())
    private val letterboxScanRunnable = Runnable { detectAndCropBakedLetterbox() }
    private var reelVideoPlayer: ExoPlayer? = null
    private var sharedVideoView: PlayerView? = null
    private var activePageHolder: FlowVH? = null
    private var activeLyricsTrackId: String = ""
    private var lyricsLoadingTrackId: String = ""
    private var activeLyricsData: LyricsData = LyricsData()
    private var activePlainLyricLines: List<String> = emptyList()
    private var lastShownLyricText: String = ""
    private var lastObservedTrackId: String = ""
    private var lastObservedPlaying: Boolean? = null
    private var lastObservedVideoCount: Int = -1
    private var lastObservedVideoSearching: Boolean? = null
    private var lastObservedVideoEnabled: Boolean? = null
    private lateinit var adapter: FlowPagerAdapter

    companion object {
        fun launch(context: Context, tracks: List<MusicTrack>, startIndex: Int = 0) {
            if (tracks.isNotEmpty() && MusicPlayerController.state.value.currentTrack == null) {
                MusicPlayerController.playQueue(context, tracks, startIndex)
            }
            val intent = Intent(context, MusicFlowActivity::class.java)
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MusicPlayerController.init(this)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val dp = resources.displayMetrics.density
        val rawTheme = MusicThemeManager.current(this)
        val theme = if (rawTheme.isLight) MusicThemeManager.themes.first() else rawTheme
        currentTheme = theme
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = false

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            keepScreenOn = true
        }

        pager = ViewPager2(this).apply {
            orientation = ViewPager2.ORIENTATION_VERTICAL
            offscreenPageLimit = 1
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(pager)

        // Minimal Floating Top Bar (Back · Music Flow · Quality Pill · Art / Video Switch)
        topOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }
        backBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_p_back)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            background = MusicThemeManager.pillDrawable(Color.parseColor("#88000000"), Color.parseColor("#3DFFFFFF"), 18f, dp)
            setPadding((9 * dp).toInt(), (9 * dp).toInt(), (9 * dp).toInt(), (9 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams((38 * dp).toInt(), (38 * dp).toInt())
            setOnClickListener {
                MusicHaptics.tick(it)
                finish()
            }
        }
        flowTitlePill = TextView(this).apply {
            text = "✦ Flow"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            setPadding((11 * dp).toInt(), (6 * dp).toInt(), (11 * dp).toInt(), (6 * dp).toInt())
            background = MusicThemeManager.pillDrawable(Color.parseColor("#88000000"), Color.parseColor("#38FFFFFF"), 18f, dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (8 * dp).toInt() }
        }
        scaleModePill = TextView(this).apply {
            text = "Full"
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            setPadding((9 * dp).toInt(), (6 * dp).toInt(), (9 * dp).toInt(), (6 * dp).toInt())
            background = MusicThemeManager.pillDrawable(Color.parseColor("#9E000000"), Color.parseColor("#44FFFFFF"), 16f, dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (6 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.tick(it)
                animateTapBounce(it)
                fullFrameMode = !fullFrameMode
                applyScaleModeToVideoView()
                updateTopModeUi(MusicPlayerController.state.value)
            }
        }
        qualityPill = TextView(this).apply {
            text = "HD ▾"
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            setPadding((10 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt())
            background = MusicThemeManager.pillDrawable(Color.parseColor("#9E000000"), Color.parseColor("#44FFFFFF"), 16f, dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (6 * dp).toInt() }
            setOnClickListener {
                MusicHaptics.tick(it)
                animateTapBounce(it)
                showQualityBottomSheet()
            }
        }
        modeSegment = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((3 * dp).toInt(), (3 * dp).toInt(), (3 * dp).toInt(), (3 * dp).toInt())
            background = MusicThemeManager.pillDrawable(Color.parseColor("#99000000"), Color.parseColor("#3DFFFFFF"), 18f, dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        artModeBtn = TextView(this).apply {
            text = "Art Mode"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
            setOnClickListener {
                MusicHaptics.confirm(it)
                animateTapBounce(it)
                videoEnabled = false
                updateTopModeUi(MusicPlayerController.state.value)
                stopReelVideo()
            }
        }
        videoModeBtn = TextView(this).apply {
            text = "Video Reel"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
            setOnClickListener {
                MusicHaptics.confirm(it)
                animateTapBounce(it)
                videoEnabled = true
                triedVideoUrls.clear()
                requestedVideoTrackId = ""
                activeVideoTrackId = ""
                val st = MusicPlayerController.state.value
                updateTopModeUi(st)
                MusicPlayerController.ensureVideoOptions(this@MusicFlowActivity)
                syncVideoForCurrentTrack(st.currentTrack?.id.orEmpty(), st.videoOptions, st.isPlaying)
            }
        }
        modeSegment.addView(artModeBtn)
        modeSegment.addView(videoModeBtn)
        topOverlay.addView(backBtn)
        topOverlay.addView(flowTitlePill)
        topOverlay.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        topOverlay.addView(scaleModePill)
        topOverlay.addView(qualityPill)
        topOverlay.addView(modeSegment)
        root.addView(topOverlay)
        updateTopModeUi(MusicPlayerController.state.value)

        ViewCompat.setOnApplyWindowInsetsListener(topOverlay) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()).top
            v.setPadding((14 * dp).toInt(), top + (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
            insets
        }

        setContentView(root)

        val initialSt = MusicPlayerController.state.value
        val curQ = initialSt.queue
        tracks = if (curQ.isNotEmpty()) {
            curQ.toMutableList()
        } else {
            MusicPlayerController.getRecentTracks(this).toMutableList()
        }
        adapter = FlowPagerAdapter(dp, theme)
        pager.adapter = adapter
        if (tracks.isEmpty()) {
            lifecycleScope.launch {
                val seed = withContext(Dispatchers.IO) { MusicRepository.fetchHomeFeed().trendingTracks }
                if (seed.isNotEmpty() && !isFinishing) {
                    tracks = seed.toMutableList()
                    MusicPlayerController.playQueue(this@MusicFlowActivity, tracks, 0)
                    adapter.notifyDataSetChanged()
                }
            }
        } else if (initialSt.currentIndex in tracks.indices) {
            pager.setCurrentItem(initialSt.currentIndex, false)
        }
        pager.post {
            if (!isFinishing && !isDestroyed) {
                MusicPlayerController.state.value.currentTrack?.let { tr ->
                    bindActivePageForTrack(pager.currentItem, tr)
                }
            }
        }

        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val tr = tracks.getOrNull(position) ?: return
                val cur = MusicPlayerController.state.value.currentTrack
                if (cur?.id != tr.id) {
                    requestedVideoTrackId = ""
                    MusicPlayerController.playQueue(this@MusicFlowActivity, tracks, position)
                }
                if (videoEnabled && tr.id != requestedVideoTrackId) {
                    requestedVideoTrackId = tr.id
                    MusicPlayerController.ensureVideoOptions(this@MusicFlowActivity)
                }
                bindActivePageForTrack(position, tr)
            }
        })

        observePlayerState()
    }

    private fun observePlayerState() {
        lifecycleScope.launch {
            MusicPlayerController.state.collectLatest { st ->
                val tr = st.currentTrack ?: return@collectLatest
                val trackChanged = tr.id != lastObservedTrackId
                val playChanged = st.isPlaying != lastObservedPlaying
                val videoChanged = st.videoOptions.size != lastObservedVideoCount ||
                    st.isVideoSearching != lastObservedVideoSearching ||
                    videoEnabled != lastObservedVideoEnabled

                if (st.queue.isNotEmpty() && st.queue.size != tracks.size) {
                    tracks = st.queue.toMutableList()
                    adapter.notifyDataSetChanged()
                }
                if (st.currentIndex in tracks.indices && pager.currentItem != st.currentIndex) {
                    pager.setCurrentItem(st.currentIndex, true)
                }
                if (trackChanged || playChanged || videoChanged) {
                    lastObservedTrackId = tr.id
                    lastObservedPlaying = st.isPlaying
                    lastObservedVideoCount = st.videoOptions.size
                    lastObservedVideoSearching = st.isVideoSearching
                    lastObservedVideoEnabled = videoEnabled

                    if (st.isPlaying || videoEnabled) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    if (videoEnabled && st.videoOptions.isEmpty() && !st.isVideoSearching && tr.id != requestedVideoTrackId) {
                        requestedVideoTrackId = tr.id
                        MusicPlayerController.ensureVideoOptions(this@MusicFlowActivity)
                    }
                    bindActivePageForTrack(pager.currentItem, tr)
                    syncVideoForCurrentTrack(tr.id, st.videoOptions, st.isPlaying)
                    updateTopModeUi(st)
                    loadLyricsIfNeeded(tr)
                }
                activePageHolder?.updatePlaybackUi(st, activeLyricsData)
            }
        }
    }

    private fun bindActivePageForTrack(position: Int, tr: MusicTrack) {
        val rv = pager.getChildAt(0) as? RecyclerView ?: return
        val holder = rv.findViewHolderForAdapterPosition(position) as? FlowVH
        if (holder == null) {
            pager.post {
                if (!isFinishing && !isDestroyed && pager.currentItem == position) {
                    val h2 = (pager.getChildAt(0) as? RecyclerView)?.findViewHolderForAdapterPosition(position) as? FlowVH
                    if (h2 != null) {
                        activePageHolder = h2
                        if (videoEnabled && reelVideoPlayer != null && activeVideoTrackId == tr.id) {
                            attachVideoViewToHolder(h2)
                        }
                        h2.updatePlaybackUi(MusicPlayerController.state.value, activeLyricsData)
                    }
                }
            }
            return
        }
        if (activePageHolder !== holder) {
            activePageHolder = holder
            if (videoEnabled && reelVideoPlayer != null && activeVideoTrackId == tr.id) {
                attachVideoViewToHolder(holder)
            }
        } else if (videoEnabled && reelVideoPlayer != null && activeVideoTrackId == tr.id &&
            (sharedVideoView?.parent !== holder.videoSlot || sharedVideoView?.player !== reelVideoPlayer)
        ) {
            attachVideoViewToHolder(holder)
        }
        activePageHolder?.updatePlaybackUi(MusicPlayerController.state.value, activeLyricsData)
    }

    private fun applyScaleModeToVideoView() {
        val pv = sharedVideoView ?: return
        val isPortraitSource = lastVideoHeight > lastVideoWidth && lastVideoHeight > 0
        if (fullFrameMode && !isPortraitSource) {
            pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            currentReelScale = 1.0f
            pv.animate().cancel()
            pv.scaleX = 1.0f
            pv.scaleY = 1.0f
            pv.translationY = 0f
        } else {
            pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            currentReelScale = if (lastVideoWidth > lastVideoHeight && !fullFrameMode) 1.06f else 1.0f
            pv.scaleX = currentReelScale
            pv.scaleY = currentReelScale
        }
        pv.requestLayout()
    }

    private fun attachVideoViewToHolder(holder: FlowVH) {
        val pv = sharedVideoView ?: (LayoutInflater.from(this)
            .inflate(R.layout.view_flow_texture_player, holder.videoSlot, false) as PlayerView).apply {
            sharedVideoView = this
        }
        applyScaleModeToVideoView()
        if (pv.parent !== holder.videoSlot) {
            (pv.parent as? ViewGroup)?.removeView(pv)
            holder.videoSlot.addView(pv)
        }
        if (pv.player !== reelVideoPlayer) {
            pv.player = reelVideoPlayer
        }
        if (videoFrameRendered) {
            holder.videoSlot.visibility = View.VISIBLE
            holder.videoSlot.alpha = 1f
            holder.artCard.isVisible = false
            holder.artGlow.isVisible = false
        } else {
            // Keep VISIBLE at 0.01f so Android attaches SurfaceTexture and triggers onRenderedFirstFrame()
            holder.videoSlot.visibility = View.VISIBLE
            holder.videoSlot.alpha = 0.01f
            holder.artCard.isVisible = true
            holder.artGlow.isVisible = true
        }
    }

    private fun syncVideoForCurrentTrack(
        trackId: String,
        options: List<YouTubeNewPipeSource.VideoQualityOption>,
        isPlaying: Boolean
    ) {
        if (!videoEnabled || options.isEmpty() || trackId.isBlank()) {
            stopReelVideo()
            return
        }
        if (activeVideoTrackId == trackId && reelVideoPlayer != null) {
            reelVideoPlayer?.playWhenReady = isPlaying
            activePageHolder?.let { h ->
                if (sharedVideoView?.parent !== h.videoSlot || sharedVideoView?.player !== reelVideoPlayer) {
                    attachVideoViewToHolder(h)
                }
            }
            return
        }
        if (activeVideoTrackId != trackId) {
            triedVideoUrls.clear()
            pendingSeekSyncedTrackId = ""
            lastVideoWidth = 0
            lastVideoHeight = 0
        }
        val available = options.filterNot { it.videoUrl in triedVideoUrls }.ifEmpty { options }
        val prefHeight = MusicThemeManager.getPreferredVideoQuality(this).toIntOrNull()
        val pick = if (prefHeight != null) {
            available.minByOrNull { kotlin.math.abs(it.height - prefHeight) }
        } else {
            available
                .sortedWith(
                    compareByDescending<YouTubeNewPipeSource.VideoQualityOption> { it.height.coerceAtMost(1080) }
                        .thenByDescending { it.height }
                        .thenByDescending { it.isMuxed }
                )
                .firstOrNull()
        } ?: return

        activeVideoTrackId = trackId
        activeReelVideoUrl = pick.videoUrl
        activeQualityHeight = pick.height
        videoFrameRendered = false
        currentReelScale = 1.04f
        sharedVideoView?.let {
            it.animate().cancel()
            it.scaleX = currentReelScale
            it.scaleY = currentReelScale
            it.translationY = 0f
        }
        activePageHolder?.let {
            it.videoSlot.visibility = View.VISIBLE
            it.videoSlot.alpha = 0.01f
            it.artCard.isVisible = true
            it.artCard.alpha = 1f
            it.artCard.scaleX = 1f
            it.artCard.scaleY = 1f
            it.artGlow.isVisible = true
        }
        val rp = reelVideoPlayer ?: run {
            val okFactory = OkHttpDataSource.Factory(NetClient.videoClient)
            val resolving = ResolvingDataSource.Factory(okFactory) { spec ->
                val hdrs = YouTubeNewPipeSource.mediaHeadersForUrl(spec.uri.toString())
                spec.buildUpon().setHttpRequestHeaders(spec.httpRequestHeaders + hdrs).build()
            }
            val chunked = YouTubeChunkedDataSource.Factory(resolving, 2L * 1024L * 1024L)
            val msFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, chunked))
                .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(3))
            val selector = DefaultTrackSelector(this).apply {
                setParameters(
                    buildUponParameters()
                        .setMaxVideoSize(1920, 1080)
                        .setMaxVideoBitrate(24_000_000)
                        .setForceHighestSupportedBitrate(true)
                )
            }
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(8_000, 24_000, 250, 750)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
            ExoPlayer.Builder(this)
                .setTrackSelector(selector)
                .setMediaSourceFactory(msFactory)
                .setLoadControl(loadControl)
                .build()
                .also { created ->
                    created.volume = 0f
                    created.repeatMode = Player.REPEAT_MODE_ALL
                    created.addListener(object : Player.Listener {
                        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                            lastVideoWidth = videoSize.width
                            lastVideoHeight = videoSize.height
                            applyScaleModeToVideoView()
                            if (!fullFrameMode) scheduleLetterboxCropCheck(340L)
                        }
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY && pendingSeekSyncedTrackId != activeVideoTrackId) {
                                pendingSeekSyncedTrackId = activeVideoTrackId
                                val audioPos = MusicPlayerController.state.value.positionMs
                                val vDur = created.duration
                                if (audioPos > 1500L && (vDur <= 0L || audioPos + 1500L < vDur)) {
                                    created.seekTo(audioPos)
                                }
                            }
                        }
                        override fun onRenderedFirstFrame() {
                            videoFrameRendered = true
                            activePageHolder?.let { h ->
                                attachVideoViewToHolder(h)
                                h.videoSlot.animate().cancel()
                                h.videoSlot.visibility = View.VISIBLE
                                h.videoSlot.alpha = 0f
                                h.videoSlot.animate().alpha(1f).setDuration(240L).setInterpolator(DecelerateInterpolator()).start()
                                h.artCard.animate().cancel()
                                h.artCard.animate()
                                    .alpha(0f)
                                    .scaleX(0.96f)
                                    .scaleY(0.96f)
                                    .setDuration(200L)
                                    .setInterpolator(DecelerateInterpolator())
                                    .withEndAction {
                                        h.artCard.isVisible = false
                                        h.artCard.alpha = 1f
                                        h.artCard.scaleX = 1f
                                        h.artCard.scaleY = 1f
                                    }
                                    .start()
                                h.artGlow.isVisible = false
                            }
                            updateTopModeUi(MusicPlayerController.state.value)
                            if (!fullFrameMode) {
                                scheduleLetterboxCropCheck(280L)
                                scheduleLetterboxCropCheck(1000L)
                                scheduleLetterboxCropCheck(2200L)
                            }
                        }
                        override fun onPlayerError(error: PlaybackException) {
                            if (activeReelVideoUrl.isNotBlank()) triedVideoUrls.add(activeReelVideoUrl)
                            val curSt = MusicPlayerController.state.value
                            val nextOpt = curSt.videoOptions.filterNot { it.videoUrl in triedVideoUrls }.maxByOrNull { it.height }
                            if (nextOpt != null && curSt.currentTrack?.id == activeVideoTrackId && !isFinishing) {
                                activeVideoTrackId = ""
                                syncVideoForCurrentTrack(curSt.currentTrack?.id.orEmpty(), curSt.videoOptions, curSt.isPlaying)
                            } else {
                                stopReelVideo()
                                updateTopModeUi(curSt)
                            }
                        }
                    })
                    reelVideoPlayer = created
                }
        }
        activePageHolder?.let { attachVideoViewToHolder(it) }
        rp.setMediaItem(MediaItem.fromUri(pick.videoUrl))
        rp.prepare()
        rp.playWhenReady = isPlaying
        updateTopModeUi(MusicPlayerController.state.value)
    }

    private fun stopReelVideo() {
        flowHandler.removeCallbacks(letterboxScanRunnable)
        val wasActive = activeVideoTrackId.isNotEmpty() || videoFrameRendered || sharedVideoView?.player != null
        videoFrameRendered = false
        activeVideoTrackId = ""
        activeReelVideoUrl = ""
        activeQualityHeight = 0
        currentReelScale = 1.04f
        if (wasActive) {
            runCatching {
                reelVideoPlayer?.pause()
                reelVideoPlayer?.clearMediaItems()
            }
            sharedVideoView?.player = null
        }
        activePageHolder?.let { h ->
            h.videoSlot.animate().cancel()
            h.videoSlot.isVisible = false
            h.videoSlot.alpha = 0f
            h.artGlow.isVisible = true
            if (wasActive && !h.artCard.isVisible) {
                h.artCard.animate().cancel()
                h.artCard.isVisible = true
                h.artCard.alpha = 0f
                h.artCard.scaleX = 0.95f
                h.artCard.scaleY = 0.95f
                h.artCard.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else if (!h.artCard.isVisible) {
                h.artCard.isVisible = true
                h.artCard.alpha = 1f
                h.artCard.scaleX = 1f
                h.artCard.scaleY = 1f
            }
        }
        updateTopModeUi(MusicPlayerController.state.value)
    }

    private fun updateTopModeUi(st: MusicPlaybackState) {
        if (!::artModeBtn.isInitialized) return
        val dp = resources.displayMetrics.density
        val ctaText = MusicThemeManager.ctaTextColor(currentTheme)
        val curId = st.currentTrack?.id.orEmpty()
        val videoPlayingNow = videoEnabled && videoFrameRendered && activeVideoTrackId == curId && reelVideoPlayer != null
        val isVideoLoading = videoEnabled && !videoPlayingNow &&
            (st.isVideoSearching || st.videoOptions.isNotEmpty())

        if (videoPlayingNow) {
            videoModeBtn.text = "Video Reel"
            videoModeBtn.background = MusicThemeManager.ctaDrawable(currentTheme, 15f, dp)
            videoModeBtn.setTextColor(ctaText)
            artModeBtn.background = null
            artModeBtn.setTextColor(Color.parseColor("#CBD5E1"))
            scaleModePill.isVisible = true
            scaleModePill.text = if (fullFrameMode) "Full" else "Crop"
            qualityPill.isVisible = true
            qualityPill.text = if (activeQualityHeight > 0) "${activeQualityHeight}p ▾" else "HD ▾"
        } else {
            // Stay visually in Art Mode while video is loading or when user selected Art Mode
            artModeBtn.background = MusicThemeManager.ctaDrawable(currentTheme, 15f, dp)
            artModeBtn.setTextColor(ctaText)
            videoModeBtn.background = null
            videoModeBtn.text = if (isVideoLoading) "Loading..." else "Video Reel"
            videoModeBtn.setTextColor(Color.parseColor("#CBD5E1"))
            scaleModePill.isVisible = false
            qualityPill.isVisible = false
        }
    }

    private fun showQualityBottomSheet() {
        val st = MusicPlayerController.state.value
        val tr = st.currentTrack ?: return
        val opts = st.videoOptions.distinctBy { it.height }.sortedByDescending { it.height }
        if (opts.isEmpty()) {
            MusicPlayerController.ensureVideoOptions(this)
            Toast.makeText(this, "Fetching video qualities...", Toast.LENGTH_SHORT).show()
            return
        }
        val dp = resources.displayMetrics.density
        val dialog = BottomSheetDialog(this)
        val rootSheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val r = 24f * dp
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB09090B"))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setStroke((1 * dp).toInt().coerceAtLeast(1), Color.parseColor("#33FFFFFF"))
            }
            setPadding((20 * dp).toInt(), (16 * dp).toInt(), (20 * dp).toInt(), (24 * dp).toInt())
        }
        rootSheet.addView(TextView(this).apply {
            text = "Reel Video Quality"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, (12 * dp).toInt())
        })
        val curPref = MusicThemeManager.getPreferredVideoQuality(this)
        val choices: List<Pair<String, String>> = listOf("auto" to "Auto (Best HD)") +
            opts.map { it.height.toString() to "${it.height}p HD" }

        for ((key, label) in choices) {
            val isSelected = curPref == key || (key != "auto" && key.toIntOrNull() == activeQualityHeight && curPref != "auto")
            rootSheet.addView(TextView(this).apply {
                text = if (isSelected) "$label ✓" else label
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isSelected) MusicThemeManager.ctaTextColor(currentTheme) else Color.WHITE)
                background = if (isSelected) {
                    MusicThemeManager.ctaDrawable(currentTheme, 14f, dp)
                } else {
                    MusicThemeManager.pillDrawable(Color.parseColor("#24FFFFFF"), Color.parseColor("#33FFFFFF"), 14f, dp)
                }
                setPadding((16 * dp).toInt(), (13 * dp).toInt(), (16 * dp).toInt(), (13 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
                setOnClickListener {
                    MusicHaptics.confirm(it)
                    MusicThemeManager.setPreferredVideoQuality(this@MusicFlowActivity, key)
                    videoEnabled = true
                    triedVideoUrls.clear()
                    activeVideoTrackId = ""
                    syncVideoForCurrentTrack(tr.id, st.videoOptions, st.isPlaying)
                    dialog.dismiss()
                }
            })
        }
        dialog.setContentView(rootSheet)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()
    }

    private fun scheduleLetterboxCropCheck(delayMs: Long) {
        flowHandler.postDelayed(letterboxScanRunnable, delayMs)
    }

    private fun detectAndCropBakedLetterbox() {
        if (isFinishing || isDestroyed || !videoEnabled || reelVideoPlayer == null) return
        val pv = sharedVideoView ?: return
        val tv = pv.videoSurfaceView as? TextureView ?: return
        val bmp = runCatching { tv.getBitmap(48, 48) }.getOrNull() ?: return
        try {
            val cols = intArrayOf(6, 14, 21, 27, 34, 42)
            fun isBarRow(y: Int): Boolean {
                var darkCount = 0
                for (x in cols) {
                    val c = bmp.getPixel(x, y)
                    val maxCh = maxOf(Color.red(c), Color.green(c), Color.blue(c))
                    if (maxCh < 26) darkCount++
                }
                return darkCount >= 5
            }
            var topBars = 0
            while (topBars < 15 && isBarRow(topBars)) topBars++
            var bottomBars = 0
            while (bottomBars < 15 && isBarRow(47 - bottomBars)) bottomBars++
            val totalBars = topBars + bottomBars
            if (topBars >= 2 && bottomBars >= 2 && totalBars in 4..20 && kotlin.math.abs(topBars - bottomBars) <= 5) {
                var brightRows = 0
                for (y in (topBars + 1) until (47 - bottomBars)) {
                    var rowMax = 0
                    for (x in cols) {
                        val c = bmp.getPixel(x, y)
                        rowMax = maxOf(rowMax, Color.red(c), Color.green(c), Color.blue(c))
                    }
                    if (rowMax >= 38) brightRows++
                }
                if (brightRows >= 8) {
                    val activeFraction = ((48 - totalBars).toFloat() / 48f).coerceIn(0.58f, 0.96f)
                    val targetScale = ((1.03f / activeFraction)).coerceIn(1.06f, 1.54f)
                    val viewH = pv.height.toFloat().coerceAtLeast(1f)
                    val shiftY = ((bottomBars - topBars) / 96f) * viewH * targetScale
                    if (targetScale > currentReelScale + 0.03f) {
                        currentReelScale = targetScale
                        pv.animate()
                            .scaleX(targetScale)
                            .scaleY(targetScale)
                            .translationY(shiftY)
                            .setDuration(240L)
                            .start()
                    }
                }
            }
        } finally {
            bmp.recycle()
        }
    }

    private fun animateTapBounce(view: View) {
        view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(75L).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(140L).setInterpolator(OvershootInterpolator(1.6f)).start()
        }.start()
    }

    private fun loadLyricsIfNeeded(track: MusicTrack, force: Boolean = false) {
        if (!force && activeLyricsTrackId == track.id) return
        activeLyricsTrackId = track.id
        lyricsLoadingTrackId = track.id
        activeLyricsData = LyricsData()
        activePlainLyricLines = emptyList()
        lastShownLyricText = ""
        activePageHolder?.updatePlaybackUi(MusicPlayerController.state.value, activeLyricsData)
        lifecycleScope.launch {
            val lyr = withContext(Dispatchers.IO) { MusicRepository.fetchLyrics(track) }
            if (activeLyricsTrackId == track.id && !isFinishing) {
                lyricsLoadingTrackId = ""
                activeLyricsData = lyr
                activePlainLyricLines = lyr.plainLyrics.lines().map { it.trim() }.filter { it.isNotBlank() }
                activePageHolder?.updatePlaybackUi(MusicPlayerController.state.value, activeLyricsData)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        reelVideoPlayer?.playWhenReady = false
    }

    override fun onResume() {
        super.onResume()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val st = MusicPlayerController.state.value
        if (videoEnabled && st.isPlaying && activeVideoTrackId.isNotBlank()) {
            reelVideoPlayer?.playWhenReady = true
        }
    }

    override fun onDestroy() {
        flowHandler.removeCallbacksAndMessages(null)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        runCatching { reelVideoPlayer?.release() }
        reelVideoPlayer = null
        sharedVideoView = null
        super.onDestroy()
    }

    inner class FlowPagerAdapter(
        private val dp: Float,
        private val theme: MusicTheme
    ) : RecyclerView.Adapter<FlowVH>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FlowVH {
            val root = FrameLayout(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.BLACK)
            }

            val blurBg = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRenderEffect(RenderEffect.createBlurEffect(64f, 64f, Shader.TileMode.CLAMP))
                } else {
                    alpha = 0.42f
                }
            }
            root.addView(blurBg)

            val videoSlot = FrameLayout(parent.context).apply {
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            root.addView(videoSlot)

            val scrim = View(parent.context).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.parseColor("#55000000"),
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                        Color.parseColor("#D8000000")
                    )
                )
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            root.addView(scrim)

            val artGlow = View(parent.context).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(theme.accentColor, 140),
                        ColorUtils.setAlphaComponent(theme.accentEndColor, 95)
                    )
                ).apply {
                    shape = GradientDrawable.OVAL
                }
                alpha = 0.55f
                layoutParams = FrameLayout.LayoutParams((326 * dp).toInt(), (326 * dp).toInt(), Gravity.CENTER).apply {
                    bottomMargin = (36 * dp).toInt()
                }
            }
            root.addView(artGlow)

            val artCard = MaterialCardView(parent.context).apply {
                radius = 24f * dp
                cardElevation = 12f * dp
                strokeWidth = (1f * dp).toInt().coerceAtLeast(1)
                strokeColor = Color.parseColor("#3DFFFFFF")
                layoutParams = FrameLayout.LayoutParams((286 * dp).toInt(), (286 * dp).toInt(), Gravity.CENTER).apply {
                    bottomMargin = (36 * dp).toInt()
                }
            }
            val artImg = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            artCard.addView(artImg)
            root.addView(artCard)

            val centerPlayGlyph = ImageView(parent.context).apply {
                setImageResource(R.drawable.ic_play_arrow_solid)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                background = MusicThemeManager.pillDrawable(
                    Color.parseColor("#9E000000"),
                    Color.parseColor("#44FFFFFF"),
                    38f,
                    dp
                )
                setPadding((20 * dp).toInt(), (20 * dp).toInt(), (20 * dp).toInt(), (20 * dp).toInt())
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams((76 * dp).toInt(), (76 * dp).toInt(), Gravity.CENTER).apply {
                    bottomMargin = (36 * dp).toInt()
                }
            }
            root.addView(centerPlayGlyph)

            val heartBurst = ImageView(parent.context).apply {
                setImageResource(R.drawable.ic_heart)
                imageTintList = ColorStateList.valueOf(Color.parseColor("#FF2E54"))
                alpha = 0f
                scaleX = 0.2f
                scaleY = 0.2f
                layoutParams = FrameLayout.LayoutParams((86 * dp).toInt(), (86 * dp).toInt(), Gravity.CENTER).apply {
                    bottomMargin = (36 * dp).toInt()
                }
            }
            root.addView(heartBurst)

            // Bottom area: Live Lyric line + Metadata + Action Rail + Slim Progress Bar
            val bottomWrap = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((18 * dp).toInt(), 0, (16 * dp).toInt(), (36 * dp).toInt())
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM
                )
            }
            ViewCompat.setOnApplyWindowInsetsListener(bottomWrap) { v, insets ->
                val bottomNav = insets.getInsets(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()).bottom
                v.setPadding((18 * dp).toInt(), 0, (16 * dp).toInt(), bottomNav + (34 * dp).toInt())
                insets
            }

            val midRow = LinearLayout(parent.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
            }

            val metaCol = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (12 * dp).toInt()
                }
            }
            val lyricPrimary = TextView(parent.context).apply {
                setTextColor(Color.WHITE)
                textSize = 19f
                setTypeface(null, Typeface.BOLD)
                maxLines = 2
                visibility = View.GONE
                setShadowLayer(8f, 0f, 2f, Color.BLACK)
            }
            val lyricNext = TextView(parent.context).apply {
                setTextColor(Color.parseColor("#99FFFFFF"))
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                maxLines = 1
                visibility = View.GONE
                setPadding(0, (2 * dp).toInt(), 0, (12 * dp).toInt())
            }
            val titleTv = TextView(parent.context).apply {
                setTextColor(Color.WHITE)
                textSize = 21f
                setTypeface(null, Typeface.BOLD)
                maxLines = 1
            }
            val artistTv = TextView(parent.context).apply {
                setTextColor(Color.parseColor("#D8E2F0"))
                textSize = 14f
                maxLines = 1
                setPadding(0, (2 * dp).toInt(), 0, (8 * dp).toInt())
            }
            val badgeTv = TextView(parent.context).apply {
                setTextColor(Color.WHITE)
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setPadding((10 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt())
                background = MusicThemeManager.pillDrawable(Color.parseColor("#44090C14"), Color.parseColor("#55FFFFFF"), 14f, dp)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            metaCol.addView(lyricPrimary)
            metaCol.addView(lyricNext)
            metaCol.addView(titleTv)
            metaCol.addView(artistTv)
            metaCol.addView(badgeTv)

            val railCol = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            fun makeRailBtn(iconRes: Int, labelText: String): Pair<LinearLayout, ImageView> {
                val col = LinearLayout(parent.context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(0, (6 * dp).toInt(), 0, (6 * dp).toInt())
                }
                val btn = ImageView(parent.context).apply {
                    setImageResource(iconRes)
                    imageTintList = ColorStateList.valueOf(Color.WHITE)
                    background = MusicThemeManager.pillDrawable(Color.parseColor("#660A0D16"), Color.parseColor("#40FFFFFF"), 21f, dp)
                    setPadding((9 * dp).toInt(), (9 * dp).toInt(), (9 * dp).toInt(), (9 * dp).toInt())
                    layoutParams = LinearLayout.LayoutParams((42 * dp).toInt(), (42 * dp).toInt())
                }
                val lbl = TextView(parent.context).apply {
                    text = labelText
                    textSize = 10f
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setPadding(0, (2 * dp).toInt(), 0, 0)
                }
                col.addView(btn)
                col.addView(lbl)
                return col to btn
            }
            val (likeWrap, likeIcon) = makeRailBtn(R.drawable.ic_heart_outline, "Like")
            val (videoWrap, _) = makeRailBtn(R.drawable.ic_video_cam, "Full HD")
            val (lyrWrap, lyrIcon) = makeRailBtn(R.drawable.ic_lyrics, "Lyrics")
            val (dlWrap, _) = makeRailBtn(R.drawable.ic_dl_arrow, "Save")
            val (playerWrap, _) = makeRailBtn(R.drawable.ic_nexplay_music, "Player")
            railCol.addView(likeWrap)
            railCol.addView(videoWrap)
            railCol.addView(lyrWrap)
            railCol.addView(dlWrap)
            railCol.addView(playerWrap)

            midRow.addView(metaCol)
            midRow.addView(railCol)
            bottomWrap.addView(midRow)

            val progress = ProgressBar(parent.context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 1000
                progressTintList = ColorStateList.valueOf(theme.accentColor)
                progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#44FFFFFF"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (3 * dp).toInt().coerceAtLeast(2)
                ).apply { topMargin = (14 * dp).toInt() }
            }
            bottomWrap.addView(progress)
            root.addView(bottomWrap)

            return FlowVH(
                root, blurBg, videoSlot, artGlow, artCard, artImg, centerPlayGlyph, heartBurst,
                lyricPrimary, lyricNext, titleTv, artistTv, badgeTv,
                likeWrap, likeIcon, videoWrap, lyrWrap, lyrIcon, dlWrap, playerWrap, progress
            )
        }

        override fun onBindViewHolder(holder: FlowVH, position: Int) {
            val tr = tracks[position]
            holder.bind(tr)
            if (position == pager.currentItem) {
                activePageHolder = holder
                if (videoEnabled && reelVideoPlayer != null && activeVideoTrackId == tr.id) {
                    attachVideoViewToHolder(holder)
                }
                holder.updatePlaybackUi(MusicPlayerController.state.value, activeLyricsData)
            }
        }

        override fun onViewRecycled(holder: FlowVH) {
            holder.clearAnimations()
            super.onViewRecycled(holder)
        }

        override fun getItemCount(): Int = tracks.size
    }

    inner class FlowVH(
        val root: FrameLayout,
        val blurBg: ImageView,
        val videoSlot: FrameLayout,
        val artGlow: View,
        val artCard: MaterialCardView,
        val artImg: ImageView,
        val centerPlayGlyph: ImageView,
        val heartBurst: ImageView,
        val lyricPrimary: TextView,
        val lyricNext: TextView,
        val titleTv: TextView,
        val artistTv: TextView,
        val badgeTv: TextView,
        val likeWrap: LinearLayout,
        val likeIcon: ImageView,
        val videoWrap: LinearLayout,
        val lyrWrap: LinearLayout,
        val lyrIcon: ImageView,
        val dlWrap: LinearLayout,
        val playerWrap: LinearLayout,
        val progress: ProgressBar
    ) : RecyclerView.ViewHolder(root) {

        private var boundTrack: MusicTrack? = null
        private var glowAnim: AnimatorSet? = null
        private var lastArtPlayState: Boolean? = null
        private val hidePulseRunnable = Runnable {
            centerPlayGlyph.animate()
                .alpha(0f)
                .scaleX(0.84f)
                .scaleY(0.84f)
                .setDuration(260L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { centerPlayGlyph.visibility = View.GONE }
                .start()
        }

        fun clearAnimations() {
            centerPlayGlyph.removeCallbacks(hidePulseRunnable)
            centerPlayGlyph.animate().cancel()
            centerPlayGlyph.visibility = View.GONE
            glowAnim?.cancel()
            glowAnim = null
            lastArtPlayState = null
        }

        private fun updateGlowAndArtScale(playing: Boolean) {
            if (lastArtPlayState == playing) return
            lastArtPlayState = playing
            val s = if (playing) 1.0f else 0.95f
            artCard.animate()
                .scaleX(s)
                .scaleY(s)
                .setDuration(220L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            artGlow.animate()
                .alpha(if (playing) 0.68f else 0.36f)
                .setDuration(260L)
                .start()
        }

        private fun showReelPlayPausePulse(willPlay: Boolean) {
            centerPlayGlyph.removeCallbacks(hidePulseRunnable)
            centerPlayGlyph.setImageResource(
                if (willPlay) R.drawable.ic_play_arrow_solid else R.drawable.ic_pause
            )
            centerPlayGlyph.animate().cancel()
            centerPlayGlyph.visibility = View.VISIBLE
            centerPlayGlyph.alpha = 0f
            centerPlayGlyph.scaleX = 0.78f
            centerPlayGlyph.scaleY = 0.78f
            centerPlayGlyph.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            centerPlayGlyph.postDelayed(hidePulseRunnable, 720L)
        }

        fun bind(tr: MusicTrack) {
            clearAnimations()
            boundTrack = tr
            titleTv.text = tr.title
            artistTv.text = "${tr.artist} ›"
            artistTv.setOnClickListener {
                MusicHaptics.tick(it)
                ArtistProfileActivity.launchByName(root.context, tr.artist, tr.imageUrl)
            }
            badgeTv.text = tr.displayQualityBadge()
            blurBg.load(tr.imageUrl) { crossfade(true); placeholder(R.drawable.ic_music) }
            artImg.load(tr.imageUrl) { crossfade(true); placeholder(R.drawable.ic_music) }
            val showingVideo = videoEnabled && videoFrameRendered && activeVideoTrackId == tr.id
            val loadingVideo = videoEnabled && activeVideoTrackId == tr.id && !showingVideo
            videoSlot.isVisible = showingVideo || loadingVideo
            videoSlot.alpha = when {
                showingVideo -> 1f
                loadingVideo -> 0.01f
                else -> 0f
            }
            artCard.isVisible = !showingVideo
            artGlow.isVisible = !showingVideo

            val detector = GestureDetector(root.context, object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    val willPlay = !MusicPlayerController.state.value.isPlaying
                    MusicHaptics.click(root)
                    MusicPlayerController.togglePlayPause()
                    showReelPlayPausePulse(willPlay)
                    return true
                }
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (!MusicPlayerController.isLiked(tr.id)) {
                        MusicPlayerController.toggleLike(root.context, tr)
                    }
                    MusicHaptics.confirm(root)
                    heartBurst.animate().cancel()
                    heartBurst.alpha = 1f
                    heartBurst.scaleX = 0.25f
                    heartBurst.scaleY = 0.25f
                    AnimatorSet().apply {
                        playTogether(
                            ObjectAnimator.ofFloat(heartBurst, View.SCALE_X, 0.25f, 1.18f, 1f),
                            ObjectAnimator.ofFloat(heartBurst, View.SCALE_Y, 0.25f, 1.18f, 1f)
                        )
                        duration = 280L
                        interpolator = OvershootInterpolator()
                        start()
                    }
                    heartBurst.postDelayed({ heartBurst.animate().alpha(0f).setDuration(240L).start() }, 520L)
                    return true
                }
            })
            root.setOnTouchListener { _, ev ->
                detector.onTouchEvent(ev)
                true
            }

            likeWrap.setOnClickListener {
                MusicHaptics.confirm(it)
                animateTapBounce(it)
                MusicPlayerController.toggleLike(root.context, tr)
            }
            videoWrap.setOnClickListener {
                MusicHaptics.confirm(it)
                animateTapBounce(it)
                val st = MusicPlayerController.state.value
                val intent = MusicVideoLauncher.buildIntent(
                    root.context, tr, st.videoOptions, st.positionMs, allowOnDemandResolve = true
                )
                if (intent != null) {
                    stopReelVideo()
                    root.context.startActivity(intent)
                }
            }
            lyrWrap.setOnClickListener {
                MusicHaptics.tick(it)
                animateTapBounce(it)
                showLyricsOverlay = !showLyricsOverlay
                if (showLyricsOverlay && activeLyricsData.syncedLines.isEmpty() && activePlainLyricLines.isEmpty() && lyricsLoadingTrackId != tr.id) {
                    loadLyricsIfNeeded(tr, force = true)
                }
                updatePlaybackUi(MusicPlayerController.state.value, activeLyricsData)
            }
            dlWrap.setOnClickListener {
                MusicHaptics.confirm(it)
                animateTapBounce(it)
                val target = tr.downloadTargetUrl()
                if (target.isBlank() || tr.localUri.isNotBlank()) {
                    Toast.makeText(root.context, "Already offline or unavailable", Toast.LENGTH_SHORT).show()
                } else {
                    OfflineDownloadManager.enqueueDownload(
                        context = root.context,
                        title = tr.title,
                        showTitle = tr.artist,
                        posterUrl = tr.imageUrl,
                        streamUrl = target,
                        referer = "",
                        subtitles = emptyList(),
                        isShort = false,
                        isAudio = true
                    )
                    Toast.makeText(root.context, "Downloading ${tr.title}", Toast.LENGTH_SHORT).show()
                }
            }
            playerWrap.setOnClickListener {
                MusicHaptics.tick(it)
                animateTapBounce(it)
                stopReelVideo()
                startActivity(Intent(root.context, MusicPlayerActivity::class.java))
            }
        }

        fun updatePlaybackUi(st: MusicPlaybackState, lyr: LyricsData) {
            val tr = boundTrack ?: return
            val isCurrent = st.currentTrack?.id == tr.id
            val liked = st.likedIds.contains(tr.id)
            likeIcon.setImageResource(if (liked) R.drawable.ic_heart else R.drawable.ic_heart_outline)
            likeIcon.imageTintList = ColorStateList.valueOf(
                if (liked) Color.parseColor("#FF2E54") else Color.WHITE
            )
            lyrIcon.imageTintList = ColorStateList.valueOf(
                if (showLyricsOverlay) currentTheme.accentColor else Color.WHITE
            )

            if (!isCurrent) {
                lyricPrimary.isVisible = false
                lyricNext.isVisible = false
                progress.progress = 0
                return
            }

            if (!videoEnabled || !videoFrameRendered) {
                updateGlowAndArtScale(st.isPlaying)
            }

            val dur = st.durationMs.coerceAtLeast(1L)
            progress.progress = ((st.positionMs * 1000L) / dur).toInt().coerceIn(0, 1000)

            val synced = lyr.syncedLines
            if (showLyricsOverlay) {
                if (synced.isNotEmpty()) {
                    var idx = 0
                    for (i in synced.indices) {
                        if (st.positionMs + 180L >= synced[i].timeMs) idx = i else break
                    }
                    val curLine = synced[idx].text
                    val nextLine = synced.getOrNull(idx + 1)?.text.orEmpty()
                    lyricPrimary.text = curLine
                    lyricPrimary.isVisible = true
                    lyricNext.text = nextLine
                    lyricNext.isVisible = nextLine.isNotBlank()
                    if (curLine != lastShownLyricText) {
                        lastShownLyricText = curLine
                        lyricPrimary.alpha = 0f
                        lyricPrimary.translationY = 18f
                        lyricPrimary.animate().alpha(1f).translationY(0f).setDuration(220L).start()
                    }
                } else if (activePlainLyricLines.isNotEmpty()) {
                    val pIdx = ((st.positionMs.toDouble() / dur.toDouble()) * activePlainLyricLines.size)
                        .toInt()
                        .coerceIn(0, activePlainLyricLines.lastIndex)
                    val curLine = activePlainLyricLines[pIdx]
                    val nextLine = activePlainLyricLines.getOrNull(pIdx + 1).orEmpty()
                    lyricPrimary.text = curLine
                    lyricPrimary.isVisible = true
                    lyricNext.text = nextLine
                    lyricNext.isVisible = nextLine.isNotBlank()
                    if (curLine != lastShownLyricText) {
                        lastShownLyricText = curLine
                        lyricPrimary.alpha = 0f
                        lyricPrimary.translationY = 14f
                        lyricPrimary.animate().alpha(1f).translationY(0f).setDuration(220L).start()
                    }
                } else if (lyricsLoadingTrackId == tr.id) {
                    lyricPrimary.isVisible = false
                    lyricNext.text = "Fetching lyrics..."
                    lyricNext.isVisible = true
                } else {
                    lyricPrimary.isVisible = false
                    lyricNext.isVisible = false
                }
            } else {
                lyricPrimary.isVisible = false
                lyricNext.isVisible = false
            }
        }
    }
}
