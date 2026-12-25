package com.dotwave.music.music

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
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
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import com.dotwave.music.R
import com.dotwave.music.databinding.ActivityMusicVideoBinding
import com.dotwave.music.player.PlayerMediaCache
import com.dotwave.music.utils.NetClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated lightweight Music Video player activity using YouTubeChunkedDataSource directly
 * with zero cinema/subtitle/cache interference, seamless audio handoff, and automatic fallback.
 */
@OptIn(UnstableApi::class)
class MusicVideoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMusicVideoBinding
    private var player: ExoPlayer? = null
    private var videoMediaSourceFactory: DefaultMediaSourceFactory? = null
    private var options: List<YouTubeNewPipeSource.VideoQualityOption> = emptyList()
    private var selectedOption: YouTubeNewPipeSource.VideoQualityOption? = null
    private val triedVideoUrls = mutableSetOf<String>()

    private var trackTitle: String = ""
    private var trackArtist: String = ""
    private var youtubeUrl: String = ""
    private var resumePosMs: Long = 0L
    private var reResolveAttempts = 0
    private var syncedAudioHandoffDone = false
    private var isFullscreen = true
    private var isZoomed = true
    private var detectedLetterboxScale = 1.03f
    private var userSeeking = false
    private lateinit var audioManager: android.media.AudioManager

    private val handler = Handler(Looper.getMainLooper())
    private val letterboxScanRunnable = Runnable { detectAndCropBakedLetterbox() }
    private val hideHudRunnable = Runnable {
        if (!isInPictureInPictureModeNow()) {
            binding.mvHud.animate().alpha(0f).setDuration(220L).withEndAction {
                binding.mvHud.visibility = View.GONE
                binding.mvHud.alpha = 1f
            }.start()
        }
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            val p = player ?: return
            val dur = p.duration.takeIf { it > 0 } ?: 1L
            val pos = p.currentPosition.coerceAtLeast(0L)
            if (!userSeeking) {
                binding.mvSeekBar.progress = ((pos * 1000L) / dur).toInt().coerceIn(0, 1000)
                binding.mvSeekBar.bufferedProgress = ((p.bufferedPosition.coerceAtLeast(0L) * 1000L) / dur).toInt().coerceIn(0, 1000)
                binding.mvElapsed.text = formatTime(pos)
                binding.mvDuration.text = formatTime(dur)
            }
            binding.mvSeekBar.isPlayingActive = p.isPlaying
            binding.mvPlayPauseIcon.setImageResource(
                if (p.isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow_solid
            )
            handler.postDelayed(this, 350L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMusicVideoBinding.inflate(layoutInflater)
        setContentView(binding.root)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        audioManager = getSystemService(AUDIO_SERVICE) as android.media.AudioManager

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        binding.root.setBackgroundColor(Color.BLACK)
        binding.mvPlayerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        binding.mvPlayerView.scaleX = detectedLetterboxScale
        binding.mvPlayerView.scaleY = detectedLetterboxScale
        binding.mvResizeBtn.text = "Crop"

        trackTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Music Video" }
        trackArtist = intent.getStringExtra(EXTRA_ARTIST).orEmpty()
        youtubeUrl = intent.getStringExtra(EXTRA_YOUTUBE_URL).orEmpty()
        resumePosMs = intent.getLongExtra(EXTRA_RESUME_POS_MS, 0L).coerceAtLeast(0L)
        @Suppress("UNCHECKED_CAST")
        val passedOpts = (intent.getSerializableExtra(EXTRA_OPTIONS) as? ArrayList<VideoOptionPayload>).orEmpty()
        options = passedOpts.map {
            YouTubeNewPipeSource.VideoQualityOption(
                height = it.height,
                label = it.label,
                videoUrl = it.videoUrl,
                audioUrl = it.audioUrl,
                isMuxed = it.isMuxed
            )
        }

        val theme = MusicThemeManager.current(this)
        binding.mvSeekBar.seekStyle = "apple_bar"
        binding.mvSeekBar.activeColor = theme.accentColor
        binding.mvSeekBar.trackColor = Color.parseColor("#55FFFFFF")
        binding.mvSeekBar.thumbColor = Color.WHITE
        binding.mvSeekLeftBadge.background = MusicThemeManager.pillDrawable(Color.parseColor("#AA000000"), Color.parseColor("#55FFFFFF"), 18f, resources.displayMetrics.density)
        binding.mvSeekRightBadge.background = MusicThemeManager.pillDrawable(Color.parseColor("#AA000000"), Color.parseColor("#55FFFFFF"), 18f, resources.displayMetrics.density)
        binding.mvGesturePill.background = MusicThemeManager.pillDrawable(Color.parseColor("#CC090D14"), Color.parseColor("#55FFFFFF"), 20f, resources.displayMetrics.density)

        binding.mvTitle.text = trackTitle
        binding.mvSubtitle.text = trackArtist

        applyInsets()
        setupClicks()
        setupGestures()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                exitToAudio()
            }
        })

        // Keep audio running seamlessly while video buffers; onPlayer STATE_READY hands off at exact live timestamp
        if (options.isNotEmpty()) {
            startPlayback(pickInitialOption(options), resumePosMs)
        } else {
            resolveAndStartForCurrentTrack(resumePosMs)
        }
        showHudTemporarily()
    }

    private fun applyInsets() {
        val dp = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.mvHud) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.mvTopBar.setPadding(
                (16 * dp).toInt() + bars.left,
                (12 * dp).toInt() + bars.top,
                (16 * dp).toInt() + bars.right,
                (10 * dp).toInt()
            )
            binding.mvBottomBar.setPadding(
                (18 * dp).toInt() + bars.left,
                (8 * dp).toInt(),
                (18 * dp).toInt() + bars.right,
                (16 * dp).toInt() + bars.bottom
            )
            insets
        }
    }

    private fun pickInitialOption(list: List<YouTubeNewPipeSource.VideoQualityOption>): YouTubeNewPipeSource.VideoQualityOption {
        val prefHeight = MusicThemeManager.getPreferredVideoQuality(this).toIntOrNull()
        return if (prefHeight != null) {
            list.minByOrNull { kotlin.math.abs(it.height - prefHeight) }
        } else {
            list.maxByOrNull { it.height } ?: list.first()
        } ?: list.first()
    }

    private fun resolveAndStartForCurrentTrack(posMs: Long) {
        binding.mvLoadingWrap.isVisible = true
        binding.mvLoadingText.text = "Loading Music Video..."
        lifecycleScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                YouTubeNewPipeSource.resolvePlayableVideoForTrack(trackTitle, trackArtist, youtubeUrl)
            }
            if (isFinishing || isDestroyed) return@launch
            if (resolved.isEmpty()) {
                Toast.makeText(this@MusicVideoActivity, "Music video unavailable — returning to audio", Toast.LENGTH_SHORT).show()
                exitToAudio()
                return@launch
            }
            options = resolved
            triedVideoUrls.clear()
            startPlayback(pickInitialOption(resolved), posMs)
        }
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val okFactory = OkHttpDataSource.Factory(NetClient.videoClient)
        val resolving = ResolvingDataSource.Factory(okFactory) { spec ->
            val hdrs = YouTubeNewPipeSource.mediaHeadersForUrl(spec.uri.toString())
            spec.buildUpon().setHttpRequestHeaders(spec.httpRequestHeaders + hdrs).build()
        }
        val chunked = YouTubeChunkedDataSource.Factory(resolving, 2L * 1024L * 1024L)
        val msFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, chunked))
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))
        videoMediaSourceFactory = msFactory
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 350, 900)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val selector = androidx.media3.exoplayer.trackselection.DefaultTrackSelector(this).apply {
            setParameters(
                buildUponParameters()
                    .setMaxVideoSize(1920, 1080)
                    .setMaxVideoBitrate(24_000_000)
                    .setForceHighestSupportedBitrate(true)
            )
        }
        val created = ExoPlayer.Builder(this)
            .setTrackSelector(selector)
            .setMediaSourceFactory(msFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        created.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && MusicPlayerController.state.value.isPlaying) {
                    MusicPlayerController.pauseForVideoHandoff()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                binding.mvLoadingWrap.isVisible = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY && !syncedAudioHandoffDone) {
                    syncedAudioHandoffDone = true
                    val liveAudioPos = MusicPlayerController.state.value.positionMs
                    MusicPlayerController.pauseForVideoHandoff()
                    if (liveAudioPos > 0L && kotlin.math.abs(created.currentPosition - liveAudioPos) > 650L) {
                        created.seekTo(liveAudioPos)
                    }
                }
                if (playbackState == Player.STATE_READY) {
                    handler.postDelayed(letterboxScanRunnable, 450L)
                    handler.postDelayed(letterboxScanRunnable, 1400L)
                }
                if (playbackState == Player.STATE_ENDED) {
                    advanceQueueTrack(next = true)
                }
            }

            override fun onRenderedFirstFrame() {
                handler.postDelayed(letterboxScanRunnable, 350L)
            }

            override fun onPlayerError(error: PlaybackException) {
                android.util.Log.e("OrviVideo", "MusicVideoActivity onPlayerError: ${error.errorCodeName} ${error.message}", error)
                val cur = selectedOption
                if (cur != null) triedVideoUrls.add(cur.videoUrl)
                val fallback = options.firstOrNull { it.videoUrl !in triedVideoUrls && it.isMuxed }
                    ?: options.firstOrNull { it.videoUrl !in triedVideoUrls }
                if (fallback != null && !isFinishing && !isDestroyed) {
                    val resumeAt = created.currentPosition.coerceAtLeast(resumePosMs)
                    startPlayback(fallback, resumeAt)
                    return
                }
                if (reResolveAttempts < 1 && (youtubeUrl.isNotBlank() || trackTitle.isNotBlank()) && !isDestroyed) {
                    reResolveAttempts++
                    if (youtubeUrl.isNotBlank()) YouTubeNewPipeSource.invalidateCache(youtubeUrl)
                    resolveAndStartForCurrentTrack(created.currentPosition.coerceAtLeast(resumePosMs))
                    return
                }
                Toast.makeText(this@MusicVideoActivity, "Video unavailable — switching to audio", Toast.LENGTH_SHORT).show()
                exitToAudio()
            }
        })
        player = created
        binding.mvPlayerView.player = created
        return created
    }

    private fun detectAndCropBakedLetterbox() {
        if (!isZoomed || isFinishing || isDestroyed || player == null) return
        val tv = binding.mvPlayerView.videoSurfaceView as? TextureView ?: return
        val bmp = runCatching { tv.getBitmap(48, 48) }.getOrNull() ?: return
        try {
            val cols = intArrayOf(6, 14, 21, 27, 34, 42)
            fun isBarRow(y: Int): Boolean {
                var dark = 0
                for (x in cols) {
                    val c = bmp.getPixel(x, y)
                    if (maxOf(Color.red(c), Color.green(c), Color.blue(c)) < 26) dark++
                }
                return dark >= 5
            }
            var topBars = 0
            while (topBars < 15 && isBarRow(topBars)) topBars++
            var bottomBars = 0
            while (bottomBars < 15 && isBarRow(47 - bottomBars)) bottomBars++
            val totalBars = topBars + bottomBars
            if (topBars >= 2 && bottomBars >= 2 && totalBars in 4..20 && kotlin.math.abs(topBars - bottomBars) <= 5) {
                var brightRows = 0
                for (y in (topBars + 1) until (47 - bottomBars)) {
                    for (x in cols) {
                        val c = bmp.getPixel(x, y)
                        if (maxOf(Color.red(c), Color.green(c), Color.blue(c)) >= 38) {
                            brightRows++
                            break
                        }
                    }
                }
                if (brightRows >= 8) {
                    val activeFrac = ((48 - totalBars).toFloat() / 48f).coerceIn(0.58f, 0.96f)
                    val targetScale = (1.03f / activeFrac).coerceIn(1.04f, 1.52f)
                    val vh = binding.mvPlayerView.height.toFloat().coerceAtLeast(1f)
                    val shiftY = ((bottomBars - topBars) / 96f) * vh * targetScale
                    if (targetScale > detectedLetterboxScale + 0.03f) {
                        detectedLetterboxScale = targetScale
                        binding.mvPlayerView.animate()
                            .scaleX(targetScale)
                            .scaleY(targetScale)
                            .translationY(shiftY)
                            .setDuration(220L)
                            .start()
                    }
                }
            }
        } finally {
            bmp.recycle()
        }
    }

    private fun startPlayback(option: YouTubeNewPipeSource.VideoQualityOption, posMs: Long) {
        selectedOption = option
        triedVideoUrls.add(option.videoUrl)
        binding.mvQualityBtn.text = "${option.label} ▾"
        binding.mvLoadingWrap.isVisible = true
        detectedLetterboxScale = if (isZoomed) 1.03f else 1f
        binding.mvPlayerView.animate().cancel()
        binding.mvPlayerView.scaleX = detectedLetterboxScale
        binding.mvPlayerView.scaleY = detectedLetterboxScale
        binding.mvPlayerView.translationY = 0f

        val p = ensurePlayer()
        val msFactory = videoMediaSourceFactory ?: run {
            val okFactory = OkHttpDataSource.Factory(NetClient.videoClient)
            val resolving = ResolvingDataSource.Factory(okFactory) { spec ->
                val hdrs = YouTubeNewPipeSource.mediaHeadersForUrl(spec.uri.toString())
                spec.buildUpon().setHttpRequestHeaders(spec.httpRequestHeaders + hdrs).build()
            }
            val chunked = YouTubeChunkedDataSource.Factory(resolving, 2L * 1024L * 1024L)
            DefaultMediaSourceFactory(DefaultDataSource.Factory(this, chunked))
                .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))
                .also { videoMediaSourceFactory = it }
        }

        if (option.isMuxed || option.audioUrl.isBlank()) {
            p.setMediaSource(msFactory.createMediaSource(MediaItem.fromUri(option.videoUrl)))
        } else {
            val vSource = msFactory.createMediaSource(MediaItem.fromUri(option.videoUrl))
            val aSource = msFactory.createMediaSource(MediaItem.fromUri(option.audioUrl))
            p.setMediaSource(MergingMediaSource(true, vSource, aSource))
        }
        p.prepare()
        if (posMs > 0L) p.seekTo(posMs)
        p.playWhenReady = true
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
    }

    private fun advanceQueueTrack(next: Boolean) {
        syncedAudioHandoffDone = false
        if (next) MusicPlayerController.skipNext() else MusicPlayerController.skipPrevious()
        MusicPlayerController.pauseForVideoHandoff()
        val tr = MusicPlayerController.state.value.currentTrack ?: return
        trackTitle = tr.title
        trackArtist = tr.artist
        youtubeUrl = tr.youtubeUrl
        resumePosMs = 0L
        binding.mvTitle.text = trackTitle
        binding.mvSubtitle.text = trackArtist
        resolveAndStartForCurrentTrack(0L)
    }

    private fun setupClicks() {
        binding.mvBackBtn.setOnClickListener { exitToAudio() }
        binding.mvAudioOnlyBtn.setOnClickListener { exitToAudio() }

        binding.mvPlayPauseBtn.setOnClickListener {
            showHudTemporarily()
            player?.let { p -> if (p.isPlaying) p.pause() else p.play() }
        }
        binding.mvPrevBtn.setOnClickListener {
            showHudTemporarily()
            advanceQueueTrack(next = false)
        }
        binding.mvNextBtn.setOnClickListener {
            showHudTemporarily()
            advanceQueueTrack(next = true)
        }
        binding.mvQualityBtn.setOnClickListener {
            showHudTemporarily()
            if (options.isEmpty()) return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("Music Video Quality")
                .setItems(options.map { it.label }.toTypedArray()) { _, idx ->
                    val picked = options[idx]
                    val pos = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
                    startPlayback(picked, pos)
                }
                .show()
        }
        binding.mvResizeBtn.setOnClickListener {
            showHudTemporarily()
            isZoomed = !isZoomed
            if (isZoomed) {
                binding.mvPlayerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                binding.mvPlayerView.scaleX = detectedLetterboxScale.coerceAtLeast(1.03f)
                binding.mvPlayerView.scaleY = detectedLetterboxScale.coerceAtLeast(1.03f)
                handler.postDelayed(letterboxScanRunnable, 120L)
                binding.mvResizeBtn.text = "Crop"
            } else {
                binding.mvPlayerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                binding.mvPlayerView.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(180L).start()
                binding.mvResizeBtn.text = "Fit"
            }
        }
        binding.mvFullscreenBtn.setOnClickListener {
            showHudTemporarily()
            isFullscreen = !isFullscreen
            requestedOrientation = if (isFullscreen) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        binding.mvPipBtn.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    enterPictureInPictureMode(
                        PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                    )
                }
            }
        }
        binding.mvSeekBar.onSeekListener = { prog, fromUser, isFinished ->
            if (fromUser) {
                userSeeking = !isFinished
                showHudTemporarily()
                val p = player
                if (p != null) {
                    val dur = p.duration.coerceAtLeast(1L)
                    val target = (dur * prog) / 1000L
                    binding.mvElapsed.text = formatTime(target)
                    if (isFinished) {
                        p.seekTo(target)
                    }
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupGestures() {
        var swipeMode = 0 // 0=none, 1=brightness, 2=volume, 3=seek
        var downX = 0f
        var downY = 0f
        var startBrightness = 0.5f
        var startVol = 0
        var maxVol = 15
        var seekStartPos = 0L
        var seekTargetPos = 0L
        val touchSlop = 22f * resources.displayMetrics.density

        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (binding.mvHud.isVisible) {
                    handler.removeCallbacks(hideHudRunnable)
                    binding.mvHud.animate().alpha(0f).setDuration(180L).withEndAction {
                        binding.mvHud.visibility = View.GONE
                        binding.mvHud.alpha = 1f
                    }.start()
                } else {
                    showHudTemporarily()
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val p = player ?: return false
                val dur = p.duration.coerceAtLeast(0L)
                val right = e.x >= binding.mvRoot.width * 0.5f
                val delta = if (right) 10_000L else -10_000L
                val target = (p.currentPosition + delta).coerceIn(0L, dur)
                p.seekTo(target)
                val badge = if (right) binding.mvSeekRightBadge else binding.mvSeekLeftBadge
                badge.visibility = View.VISIBLE
                badge.alpha = 1f
                badge.animate().alpha(0f).setDuration(650L).withEndAction { badge.visibility = View.GONE }.start()
                return true
            }
        })

        val touchHandler = View.OnTouchListener { _, ev ->
            detector.onTouchEvent(ev)
            val w = binding.mvRoot.width.coerceAtLeast(1)
            val h = binding.mvRoot.height.coerceAtLeast(1)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    swipeMode = 0
                    downX = ev.rawX
                    downY = ev.rawY
                    val curBr = window.attributes.screenBrightness
                    startBrightness = if (curBr >= 0f) curBr else 0.5f
                    maxVol = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    startVol = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                    seekStartPos = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
                    seekTargetPos = seekStartPos
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    if (swipeMode == 0 && (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop)) {
                        swipeMode = when {
                            kotlin.math.abs(dx) > kotlin.math.abs(dy) -> 3
                            downX < w * 0.5f -> 1
                            else -> 2
                        }
                    }
                    when (swipeMode) {
                        1 -> {
                            val deltaBr = (-dy / (h * 0.65f))
                            val newBr = (startBrightness + deltaBr).coerceIn(0.05f, 1.0f)
                            val lp = window.attributes
                            lp.screenBrightness = newBr
                            window.attributes = lp
                            binding.mvGesturePill.visibility = View.VISIBLE
                            binding.mvGesturePill.text = "☀ Brightness ${(newBr * 100).toInt()}%"
                        }
                        2 -> {
                            val deltaVol = (-dy / (h * 0.65f)) * maxVol
                            val newVol = (startVol + deltaVol.toInt()).coerceIn(0, maxVol)
                            audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, newVol, 0)
                            val pct = ((newVol.toFloat() / maxVol) * 100).toInt()
                            binding.mvGesturePill.visibility = View.VISIBLE
                            binding.mvGesturePill.text = "🔊 Volume $pct%"
                        }
                        3 -> {
                            val dur = player?.duration?.takeIf { it > 0 } ?: 1L
                            val seekDeltaMs = ((dx / w) * 90_000f).toLong()
                            seekTargetPos = (seekStartPos + seekDeltaMs).coerceIn(0L, dur)
                            userSeeking = true
                            binding.mvGesturePill.visibility = View.VISIBLE
                            binding.mvGesturePill.text = "${formatTime(seekTargetPos)} / ${formatTime(dur)}"
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (swipeMode == 3) {
                        player?.seekTo(seekTargetPos)
                        userSeeking = false
                    }
                    swipeMode = 0
                    binding.mvGesturePill.animate().alpha(0f).setDuration(260L).withEndAction {
                        binding.mvGesturePill.visibility = View.GONE
                        binding.mvGesturePill.alpha = 1f
                    }.start()
                }
            }
            true
        }
        binding.mvPlayerView.setOnTouchListener(touchHandler)
        binding.mvHud.setOnTouchListener { v, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_MOVE || ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_DOWN) {
                touchHandler.onTouch(v, ev)
            }
            false
        }
    }

    private fun showHudTemporarily() {
        binding.mvHud.visibility = View.VISIBLE
        binding.mvHud.alpha = 1f
        handler.removeCallbacks(hideHudRunnable)
        handler.postDelayed(hideHudRunnable, 3400L)
    }

    private fun isInPictureInPictureModeNow(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        binding.mvHud.isVisible = !isInPictureInPictureMode
    }

    private fun exitToAudio() {
        val pos = player?.currentPosition?.coerceAtLeast(0L) ?: resumePosMs
        val wasPlaying = player?.isPlaying == true || player?.playWhenReady == true
        MusicPlayerController.returnFromVideoHandoff(pos, wasPlaying)
        setResult(
            RESULT_OK,
            Intent().apply {
                putExtra("exitPositionMs", pos)
                putExtra("wasPlaying", wasPlaying)
            }
        )
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && player?.isPlaying == true) {
            runCatching {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                )
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching {
            player?.release()
        }
        player = null
        super.onDestroy()
    }

    private fun formatTime(ms: Long): String {
        val total = (ms / 1000L).coerceAtLeast(0L)
        return String.format("%d:%02d", total / 60L, total % 60L)
    }

    data class VideoOptionPayload(
        val height: Int,
        val label: String,
        val videoUrl: String,
        val audioUrl: String,
        val isMuxed: Boolean
    ) : java.io.Serializable

    companion object {
        const val EXTRA_TITLE = "mv_title"
        const val EXTRA_ARTIST = "mv_artist"
        const val EXTRA_YOUTUBE_URL = "mv_youtube_url"
        const val EXTRA_RESUME_POS_MS = "mv_resume_pos_ms"
        const val EXTRA_OPTIONS = "mv_options"
    }
}
