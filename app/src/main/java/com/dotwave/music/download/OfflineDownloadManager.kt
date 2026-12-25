package com.dotwave.music.download
import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.Serializable
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import com.dotwave.music.R
import com.dotwave.music.data.*
import com.dotwave.music.music.*
import com.dotwave.music.player.*
import com.dotwave.music.theme.*
import com.dotwave.music.utils.*

data class DownloadQualityOption(
    val label: String,
    val subLabel: String,
    val url: String,
    val maxHeight: Int = 0,
    val audioUrl: String = ""
) : Serializable

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED
}

data class OfflineMediaItem(
    val id: String,
    val title: String,
    val showTitle: String,
    val posterUrl: String,
    val localPath: String,
    val subtitleLocalPath: String = "",
    val subtitleLabel: String = "",
    val subtitleLang: String = "",
    val status: DownloadStatus,
    val progress: Int = 0,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val isHls: Boolean = false,
    val isShort: Boolean = false,
    val isAudio: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val errorMessage: String = ""
)

object OfflineDownloadManager {

    private const val TAG = "OfflineDownloader"
    private const val DIR_NAME = "offline_media"
    private const val INDEX_FILE = "index.json"
    private const val CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeConns = ConcurrentHashMap<String, HttpURLConnection>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
    private val lock = Any()

    private fun checkNotCancelled(downloadId: String) {
        if (downloadId.isNotBlank() && cancelledIds.contains(downloadId)) {
            throw CancellationException("Download cancelled")
        }
    }

    private val _itemsFlow = MutableStateFlow<List<OfflineMediaItem>>(emptyList())
    val itemsFlow: StateFlow<List<OfflineMediaItem>> = _itemsFlow.asStateFlow()

    @Volatile
    private var loadedOnce = false

    fun makeId(title: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(title.lowercase().trim().toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun ensureLoaded(context: Context): List<OfflineMediaItem> {
        if (!loadedOnce) {
            synchronized(lock) {
                if (!loadedOnce) {
                    val list = readIndexFromDisk(context.applicationContext)
                        .map { item ->
                            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                                item.copy(status = DownloadStatus.FAILED, errorMessage = "Interrupted")
                            } else {
                                item
                            }
                        }
                    _itemsFlow.value = list
                    loadedOnce = true
                }
            }
        }
        return _itemsFlow.value
    }

    fun getAll(context: Context): List<OfflineMediaItem> = ensureLoaded(context)

    fun findByTitle(context: Context, title: String): OfflineMediaItem? {
        val id = makeId(title)
        return ensureLoaded(context).firstOrNull { it.id == id }
    }

    fun isWifiOnlyBlocked(context: Context): Boolean {
        val prefs = context.getSharedPreferences("nexplay_settings", Context.MODE_PRIVATE)
        val musicPrefs = context.getSharedPreferences("nexplay_music_prefs", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("wifi_only", false) || musicPrefs.getBoolean("music_wifi_only_dl", false)
        if (!enabled) return false
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(net) ?: return true
        return !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun showResolutionPickerSheet(
        activity: AppCompatActivity,
        title: String,
        showTitle: String,
        posterUrl: String,
        streamUrl: String,
        referer: String,
        subtitles: List<SubtitleTrack>,
        isShort: Boolean,
        presetOptions: List<DownloadQualityOption> = emptyList(),
        extraServers: List<ServerLink> = emptyList(),
        watchUrl: String = ""
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        if (!NetworkUtils.isOnline(activity)) {
            NetworkUtils.showNoInternetDialog(activity)
            return
        }
        if (isWifiOnlyBlocked(activity)) {
            Toast.makeText(activity, "Wi-Fi Only Downloads enabled in Settings", Toast.LENGTH_LONG).show()
            return
        }

        val theme = ThemeManager.current(activity)
        val dp = activity.resources.displayMetrics.density
        val dialog = BottomSheetDialog(activity)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val r = 24f * dp
            background = GradientDrawable().apply {
                setColor(ThemeManager.modalSurfaceColor(theme))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setStroke((1f * dp).toInt().coerceAtLeast(1), theme.strokeColor)
            }
            setPadding((20 * dp).toInt(), (14 * dp).toInt(), (20 * dp).toInt(), (24 * dp).toInt())
        }

        val handle = View(activity).apply {
            layoutParams = LinearLayout.LayoutParams((42 * dp).toInt(), (4 * dp).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * dp).toInt()
            }
            background = ThemeManager.pillDrawable(theme.strokeColor, Color.TRANSPARENT, 4f, dp)
        }
        root.addView(handle)

        val headerTv = TextView(activity).apply {
            text = "Choose Download Quality"
            setTextColor(theme.primaryTextColor)
            textSize = 18.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        root.addView(headerTv)

        val subTv = TextView(activity).apply {
            text = title
            setTextColor(theme.mutedTextColor)
            textSize = 12.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, (3 * dp).toInt(), 0, (14 * dp).toInt())
        }
        root.addView(subTv)

        val listCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val loadingRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (10 * dp).toInt(), 0, (14 * dp).toInt())
        }
        loadingRow.addView(ProgressBar(activity).apply {
            layoutParams = LinearLayout.LayoutParams((22 * dp).toInt(), (22 * dp).toInt()).apply {
                marginEnd = (12 * dp).toInt()
            }
        })
        loadingRow.addView(TextView(activity).apply {
            text = "Checking available resolutions..."
            setTextColor(theme.mutedTextColor)
            textSize = 13f
        })
        listCol.addView(loadingRow)
        root.addView(listCol)

        dialog.setContentView(root)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.let { sheet ->
                sheet.setBackgroundColor(Color.TRANSPARENT)
                BottomSheetBehavior.from(sheet).state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        dialog.show()

        activity.lifecycleScope.launch {
            val options = withContext(Dispatchers.IO) {
                fetchAvailableQualities(streamUrl, referer, presetOptions, extraServers, watchUrl)
            }
            if (!dialog.isShowing) return@launch
            listCol.removeAllViews()

            options.forEachIndexed { idx, opt ->
                val isPrimary = idx == 0
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((14 * dp).toInt(), (13 * dp).toInt(), (14 * dp).toInt(), (13 * dp).toInt())
                    background = ThemeManager.pillDrawable(
                        if (isPrimary) ColorUtils.setAlphaComponent(theme.accentColor, 34) else theme.elevatedColor,
                        if (isPrimary) theme.accentColor else theme.strokeColor,
                        14f,
                        dp
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = (9 * dp).toInt()
                    }
                    setOnClickListener {
                        dialog.dismiss()
                        enqueueDownload(
                            context = activity,
                            title = title,
                            showTitle = showTitle,
                            posterUrl = posterUrl,
                            streamUrl = opt.url,
                            referer = referer,
                            subtitles = subtitles,
                            isShort = isShort,
                            audioUrl = opt.audioUrl
                        )
                    }
                }

                val leftCol = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                leftCol.addView(TextView(activity).apply {
                    text = opt.label
                    setTextColor(theme.primaryTextColor)
                    textSize = 14.5f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                })
                if (opt.subLabel.isNotBlank()) {
                    leftCol.addView(TextView(activity).apply {
                        text = opt.subLabel
                        setTextColor(theme.mutedTextColor)
                        textSize = 12f
                    })
                }
                row.addView(leftCol)

                val dlPill = TextView(activity).apply {
                    text = "⬇ Download"
                    setTextColor(Color.WHITE)
                    textSize = 12f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setPadding((12 * dp).toInt(), (7 * dp).toInt(), (12 * dp).toInt(), (7 * dp).toInt())
                    background = ThemeManager.ctaDrawable(theme, 10f, dp)
                }
                row.addView(dlPill)
                listCol.addView(row)
            }
        }
    }

    private suspend fun fetchAvailableQualities(
        streamUrl: String,
        referer: String,
        presetOptions: List<DownloadQualityOption> = emptyList(),
        extraServers: List<ServerLink> = emptyList(),
        watchUrl: String = ""
    ): List<DownloadQualityOption> {
        val merged = mutableListOf<DownloadQualityOption>()
        val seenUrls = mutableSetOf<String>()

        fun addHlsVariantsFrom(targetStreamUrl: String, targetReferer: String, serverTag: String = "") {
            if (!isHlsUrl(targetStreamUrl)) return
            runCatching {
                val (activeMasterUrl, masterText) = fetchTextWithMirrorFailover(targetStreamUrl, targetReferer)
                if (masterText.contains("#EXT-X-STREAM-INF")) {
                    val lines = masterText.lines()
                    var defaultAudioUrl = ""
                    for (raw in lines) {
                        val l = raw.trim()
                        if (l.startsWith("#EXT-X-MEDIA") && l.contains("TYPE=AUDIO", true)) {
                            val uriMatch = Regex("""URI="([^"]+)"""").find(l)?.groupValues?.getOrNull(1)
                            if (!uriMatch.isNullOrBlank()) {
                                val abs = resolveUrl(activeMasterUrl, uriMatch)
                                if (defaultAudioUrl.isBlank() || l.contains("DEFAULT=YES", true)) {
                                    defaultAudioUrl = abs
                                    if (l.contains("DEFAULT=YES", true)) break
                                }
                            }
                        }
                    }

                    data class HlsVar(val height: Int, val bw: Long, val tag: String, val url: String)
                    val found = mutableListOf<HlsVar>()
                    for (i in lines.indices) {
                        val line = lines[i].trim()
                        if (line.startsWith("#EXT-X-STREAM-INF")) {
                            val resM = Regex("""RESOLUTION=(\d+)x(\d+)""", RegexOption.IGNORE_CASE).find(line)
                            val resW = resM?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                            val resH = resM?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                            val stableOrNameH = Regex("""(?:STABLE-VARIANT-ID|NAME)="[^"]*?(2160|1080|720|480|360|240)p?[^"]*"""", RegexOption.IGNORE_CASE)
                                .find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                            val bw = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
                                .find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                            val inferredHeight = stableOrNameH ?: when {
                                resW >= 3800 || resH >= 2000 -> 2160
                                resW >= 1900 || resH >= 1000 -> 1080
                                resW >= 1200 || resH >= 680 -> 720
                                resW >= 800 || resH >= 450 -> 480
                                resW > 0 || resH > 0 -> 360
                                bw >= 4_500_000L -> 1080
                                bw >= 1_600_000L -> 720
                                bw >= 700_000L -> 480
                                bw > 0L -> 360
                                else -> 0
                            }
                            val codecs = Regex("""CODECS="([^"]+)"""").find(line)?.groupValues?.getOrNull(1).orEmpty()
                            val isHevc = codecs.contains("hvc", true) || codecs.contains("hev", true) ||
                                line.contains("hevc", true)
                            val tag = if (isHevc) "HEVC" else ""
                            val nextUrl = lines.drop(i + 1)
                                .firstOrNull { it.trim().isNotBlank() && !it.trim().startsWith("#") }
                                ?.trim()
                            if (!nextUrl.isNullOrBlank()) {
                                found.add(HlsVar(inferredHeight, bw, tag, resolveUrl(activeMasterUrl, nextUrl)))
                            }
                        }
                    }

                    found
                        .distinctBy { Triple(it.height, it.tag, it.url) }
                        .sortedWith(compareByDescending<HlsVar> { it.height }.thenByDescending { it.bw })
                        .forEach { v ->
                            if (!seenUrls.add(v.url)) return@forEach
                            val h = v.height
                            val codecTag = if (v.tag.isNotBlank()) " ${v.tag}" else ""
                            val suffix = if (serverTag.isNotBlank()) " · $serverTag" else ""
                            val qLabel = when {
                                h >= 2160 -> "4K Ultra HD$codecTag (2160p)$suffix"
                                h >= 1080 -> "Full HD$codecTag (1080p)$suffix"
                                h >= 720 -> "HD$codecTag (720p)$suffix"
                                h >= 480 -> "SD (480p)$suffix"
                                h > 0 -> "Data Saver (${h}p)$suffix"
                                else -> "Quality (${(v.bw / 1000).coerceAtLeast(100)} kbps)$suffix"
                            }
                            val mbps = if (v.bw > 0) String.format("~%.1f Mbps", v.bw / 1_000_000.0) else "HLS Stream"
                            val sub = when {
                                h >= 1080 && v.tag.isNotBlank() -> "High efficiency (smaller size)  •  $mbps"
                                h >= 1080 -> "Best clarity  •  $mbps"
                                h >= 720 -> "Balanced quality & size  •  $mbps"
                                else -> "Fast download & small size  •  $mbps"
                            }
                            merged.add(DownloadQualityOption(qLabel, sub, v.url, h, defaultAudioUrl))
                        }
                }
            }
        }

        if (presetOptions.isNotEmpty()) {
            presetOptions
                .sortedByDescending { it.maxHeight }
                .forEach { opt ->
                    if (seenUrls.add(opt.url)) merged.add(opt)
                }
        }

        addHlsVariantsFrom(streamUrl, referer)

        // Single resolved stream fallback

        if (merged.isEmpty()) {
            if (!isHlsUrl(streamUrl)) {
                val detectedQ = Regex("""(2160|1080|720|480|360)p""", RegexOption.IGNORE_CASE)
                    .find(streamUrl)?.groupValues?.getOrNull(1)?.let { "${it}p" } ?: "Original Quality"
                val sizeLabel = runCatching {
                    val conn = (URL(streamUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        instanceFollowRedirects = true
                        connectTimeout = 7_000
                        readTimeout = 7_000
                        headersFor(streamUrl, referer).forEach { (k, v) -> setRequestProperty(k, v) }
                    }
                    val len = conn.contentLengthLong
                    if (len > 0L) String.format("Direct Video  •  %.1f MB", len / (1024.0 * 1024.0)) else "Direct Video File"
                }.getOrDefault("Direct Video File")
                seenUrls.add(streamUrl)
                merged.add(DownloadQualityOption(detectedQ, sizeLabel, streamUrl, 0))
            } else {
                seenUrls.add(streamUrl)
                merged.add(DownloadQualityOption("Auto (Best Available)", "HLS Offline Stream", streamUrl, 0))
            }
        }

        // If current server only yielded <= 1 quality, probe up to 2 backup servers for lower/higher resolutions
        if (merged.size <= 1 && extraServers.size > 1) {
            for (srv in extraServers.take(3)) {
                if (srv.url.isBlank() || srv.url == streamUrl || srv.url == watchUrl) continue
                val beforeCount = merged.size
                runCatching {
                    if (isHlsUrl(srv.url)) {
                        addHlsVariantsFrom(srv.url, srv.url, srv.label)
                    }
                }
                if (merged.size == beforeCount && seenUrls.add(srv.url)) {
                    merged.add(
                        DownloadQualityOption(
                            label = "${srv.label} (Alternate Source)",
                            subLabel = "Try if primary server only offers 1 resolution",
                            url = "resolve://${srv.url}",
                            maxHeight = 0
                        )
                    )
                }
            }
        }

        return merged
            .sortedWith(compareByDescending<DownloadQualityOption> { it.maxHeight })
            .distinctBy { Triple(it.label, it.maxHeight, it.url) }
    }

    fun enqueueDownload(
        context: Context,
        title: String,
        showTitle: String,
        posterUrl: String,
        streamUrl: String,
        referer: String,
        subtitles: List<SubtitleTrack>,
        isShort: Boolean,
        audioUrl: String = "",
        isAudio: Boolean = false
    ): OfflineMediaItem {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)

        val id = makeId(if (isAudio) "audio_${title}_${showTitle}" else title)
        cancelledIds.remove(id)
        val existing = _itemsFlow.value.firstOrNull { it.id == id }
        if (existing != null && existing.status == DownloadStatus.DOWNLOADING && activeJobs[id]?.isActive == true) {
            return existing
        }

        val itemDir = File(File(appCtx.filesDir, DIR_NAME), id).apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        val initial = OfflineMediaItem(
            id = id,
            title = title,
            showTitle = showTitle,
            posterUrl = posterUrl,
            localPath = "",
            status = DownloadStatus.QUEUED,
            progress = 0,
            isHls = !isAudio && isHlsUrl(streamUrl),
            isShort = isShort,
            isAudio = isAudio
        )
        upsertItem(appCtx, initial, persist = true)

        val job = scope.launch {
            runDownload(appCtx, initial, itemDir, streamUrl, referer, subtitles, audioUrl)
        }
        activeJobs[id] = job
        return initial
    }

    fun cancelOrDelete(context: Context, id: String) {
        val appCtx = context.applicationContext
        cancelledIds.add(id)
        val conn = activeConns.remove(id)
        activeJobs.remove(id)?.cancel()
        if (conn != null) {
            scope.launch { runCatching { conn.disconnect() } }
        }
        synchronized(lock) {
            val updated = ensureLoaded(appCtx).filterNot { it.id == id }
            _itemsFlow.value = updated
            writeIndexToDisk(appCtx, updated)
        }
        scope.launch {
            runCatching { File(File(appCtx.filesDir, DIR_NAME), id).deleteRecursively() }
        }
    }

    fun clearAll(context: Context) {
        val appCtx = context.applicationContext
        activeJobs.keys.forEach { cancelledIds.add(it) }
        _itemsFlow.value.forEach { cancelledIds.add(it.id) }
        val conns = activeConns.values.toList()
        activeConns.clear()
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        scope.launch {
            conns.forEach { c -> runCatching { c.disconnect() } }
            runCatching { File(appCtx.filesDir, DIR_NAME).deleteRecursively() }
        }
        synchronized(lock) {
            _itemsFlow.value = emptyList()
            writeIndexToDisk(appCtx, emptyList())
        }
    }

    fun exportToPhoneDownloads(context: Context, item: OfflineMediaItem): Boolean {
        val path = Uri.parse(item.localPath).path ?: return false
        val src = File(path)
        if (!src.exists()) return false
        val cleanTitle = item.title.replace(Regex("""[^a-zA-Z0-9._ -]+"""), "_").trim('_', ' ').take(60)
            .ifBlank { "Orvi_Media_${System.currentTimeMillis() / 1000}" }

        if (item.isHls) {
            val dir = src.parentFile ?: return false
            val vSegs = dir.listFiles { _, name -> name.startsWith("vseg_") && name.endsWith(".ts") }
                ?.sortedBy { it.name }.orEmpty()
            val singleSegs = dir.listFiles { _, name -> name.startsWith("seg_") && name.endsWith(".ts") }
                ?.sortedBy { it.name }.orEmpty()
            val segs = if (vSegs.isNotEmpty()) vSegs else singleSegs
            if (segs.isEmpty()) return false
            val initFile = File(dir, "init.mp4").takeIf { it.exists() }
            val ext = if (initFile != null) "mp4" else "ts"
            val mime = if (initFile != null) "video/mp4" else "video/mp2t"
            return writeToMediaStoreDownloads(context, "${cleanTitle}.$ext", mime) { out ->
                val buf = ByteArray(64 * 1024)
                initFile?.inputStream()?.use { inp -> inp.copyTo(out, 64 * 1024) }
                for (seg in segs) {
                    seg.inputStream().use { inp ->
                        while (true) {
                            val n = inp.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                    }
                }
            }
        }

        val ext = src.extension.ifBlank { if (item.isAudio) "m4a" else "mp4" }
        val fileName = "${cleanTitle}.$ext"
        val mime = when (ext.lowercase()) {
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            else -> if (item.isAudio) "audio/mp4" else "video/mp4"
        }
        return writeToMediaStoreDownloads(context, fileName, mime) { out ->
            src.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
        }
    }

    private fun writeToMediaStoreDownloads(
        context: Context,
        desiredName: String,
        preferredMime: String,
        writer: (java.io.OutputStream) -> Unit
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val mimes = listOf(preferredMime, "application/octet-stream").distinct()
            val dot = desiredName.lastIndexOf('.')
            val base = if (dot > 0) desiredName.substring(0, dot) else desiredName
            val ext = if (dot > 0) desiredName.substring(dot) else ""
            val names = listOf(desiredName, "${base}_${System.currentTimeMillis() % 10000}$ext")
            for (name in names) {
                for (mime in mimes) {
                    try {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, name)
                            put(MediaStore.Downloads.MIME_TYPE, mime)
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Orvi")
                            put(MediaStore.Downloads.IS_PENDING, 1)
                        }
                        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: continue
                        try {
                            val os = resolver.openOutputStream(uri) ?: run {
                                resolver.delete(uri, null, null)
                                continue
                            }
                            os.use { out -> writer(out) }
                            val doneVals = ContentValues().apply {
                                put(MediaStore.Downloads.IS_PENDING, 0)
                            }
                            resolver.update(uri, doneVals, null, null)
                            return true
                        } catch (t: Throwable) {
                            runCatching { resolver.delete(uri, null, null) }
                            Log.w(TAG, "MediaStore stream write attempt failed ($name/$mime): ${t.message}")
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "MediaStore insert failed ($name/$mime): ${e.message}")
                    }
                }
            }
            return false
        }
        return try {
            @Suppress("DEPRECATION")
            val dlDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Orvi").apply {
                mkdirs()
            }
            val dst = File(dlDir, desiredName)
            FileOutputStream(dst).use { out -> writer(out) }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Legacy export failed: ${e.message}")
            false
        }
    }

    private fun isHlsUrl(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.contains(".mp4") || lower.contains(".mkv") || lower.contains(".webm")) return false
        if (lower.contains("r2.cloudflarestorage.com") || lower.contains("googleusercontent.com") || lower.contains("pixeldrain")) return false
        return lower.contains(".m3u8") || lower.contains("/playlist/") || lower.contains("/range/")
    }

    private fun headersFor(url: String, referer: String): Map<String, String> {
        val h = LinkedHashMap<String, String>()
        h["User-Agent"] = CHROME_UA
        h["Accept"] = "*/*"
        when {
            url.contains("googlevideo.com", true) -> {
                h.putAll(YouTubeNewPipeSource.mediaHeadersForUrl(url))
            }
            url.contains("saavncdn", true) -> {
                h["Referer"] = "https://www.jiosaavn.com/"
            }
            referer.startsWith("http", true) -> {
                h["Referer"] = referer
            }
        }
        return h
    }

    private fun openGet(
        url: String,
        referer: String,
        downloadId: String = "",
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        checkNotCancelled(downloadId)
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 30_000
        }
        headersFor(url, referer).forEach { (k, v) -> conn.setRequestProperty(k, v) }
        extraHeaders.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        if (downloadId.isNotBlank()) {
            activeConns[downloadId] = conn
            if (cancelledIds.contains(downloadId)) {
                runCatching { conn.disconnect() }
                activeConns.remove(downloadId)
                throw CancellationException("Download cancelled")
            }
        }
        return conn
    }

    private suspend fun runDownload(
        context: Context,
        initial: OfflineMediaItem,
        dir: File,
        rawStreamUrl: String,
        rawReferer: String,
        rawSubtitles: List<SubtitleTrack>,
        audioUrl: String = ""
    ) {
        val dlId = initial.id
        var current = initial.copy(status = DownloadStatus.DOWNLOADING)
        if (!cancelledIds.contains(dlId)) {
            upsertItem(context, current, persist = true)
        }

        try {
            checkNotCancelled(dlId)
            var streamUrl = rawStreamUrl
            var referer = rawReferer
            var subtitles = rawSubtitles

            if (streamUrl.startsWith("ytdl://")) {
                val ytTarget = streamUrl.removePrefix("ytdl://")
                val ytAudio = YouTubeNewPipeSource.resolveAudioStream(ytTarget)
                checkNotCancelled(dlId)
                val resolvedUrl = ytAudio?.first.orEmpty()
                if (resolvedUrl.isBlank()) {
                    throw IllegalStateException("YouTube audio extract nahi ho paaya")
                }
                streamUrl = resolvedUrl
            } else if (streamUrl.startsWith("resolve://")) {
                streamUrl = streamUrl.removePrefix("resolve://")
            }
            // Save primary subtitle offline if available
            var subPath = ""
            var subLabel = ""
            var subLang = ""
            val bestSub = subtitles.firstOrNull { it.lang.startsWith("en", true) } ?: subtitles.firstOrNull()
            if (bestSub != null && bestSub.url.startsWith("http", true)) {
                runCatching {
                    checkNotCancelled(dlId)
                    val subExt = when {
                        bestSub.url.contains(".srt", true) -> "srt"
                        bestSub.url.contains(".ass", true) -> "ass"
                        else -> "vtt"
                    }
                    val subFile = File(dir, "subtitle.$subExt")
                    val c = openGet(bestSub.url, referer, dlId)
                    if (c.responseCode in 200..299) {
                        c.inputStream.use { inp -> FileOutputStream(subFile).use { out -> inp.copyTo(out) } }
                        if (subFile.length() > 0) {
                            subPath = Uri.fromFile(subFile).toString()
                            subLabel = bestSub.label
                            subLang = bestSub.lang
                        }
                    }
                }
            }

            checkNotCancelled(dlId)
            val finalUri: String
            val finalBytes: Long
            val usedHls = !initial.isAudio && isHlsUrl(streamUrl)

            if (!usedHls) {
                val ext = when {
                    initial.isAudio && streamUrl.contains(".mp3", true) -> "mp3"
                    initial.isAudio -> "m4a"
                    streamUrl.contains(".mkv", true) -> "mkv"
                    streamUrl.contains(".webm", true) -> "webm"
                    else -> "mp4"
                }
                val outFile = File(dir, if (initial.isAudio) "audio.$ext" else "video.$ext")
                finalBytes = downloadDirectFile(dlId, streamUrl, referer, outFile) { pct, done, total ->
                    if (!cancelledIds.contains(dlId)) {
                        current = current.copy(
                            status = DownloadStatus.DOWNLOADING,
                            progress = pct.coerceIn(0, 99),
                            bytesDownloaded = done,
                            totalBytes = total
                        )
                        upsertItem(context, current, persist = false)
                    }
                }
                finalUri = Uri.fromFile(outFile).toString()
            } else {
                val localPlaylist = File(dir, "local.m3u8")
                finalBytes = downloadHlsPlaylist(dlId, streamUrl, referer, dir, localPlaylist, audioUrl) { pct, done ->
                    if (!cancelledIds.contains(dlId)) {
                        current = current.copy(
                            status = DownloadStatus.DOWNLOADING,
                            progress = pct.coerceIn(0, 99),
                            bytesDownloaded = done,
                            totalBytes = done
                        )
                        upsertItem(context, current, persist = false)
                    }
                }
                finalUri = Uri.fromFile(localPlaylist).toString()
            }

            checkNotCancelled(dlId)
            current = current.copy(
                localPath = finalUri,
                subtitleLocalPath = subPath,
                subtitleLabel = subLabel,
                subtitleLang = subLang,
                status = DownloadStatus.COMPLETED,
                progress = 100,
                bytesDownloaded = finalBytes,
                totalBytes = finalBytes,
                isHls = usedHls,
                errorMessage = ""
            )
            upsertItem(context, current, persist = true)
            if (!initial.isAudio) {
                runCatching { exportToPhoneDownloads(context.applicationContext, current) }
            }
        } catch (ce: CancellationException) {
            runCatching { dir.deleteRecursively() }
            throw ce
        } catch (e: Exception) {
            if (cancelledIds.contains(dlId)) {
                runCatching { dir.deleteRecursively() }
                throw CancellationException("Download cancelled")
            }
            Log.e(TAG, "Download failed for ${initial.title}: ${e.message}")
            current = current.copy(
                status = DownloadStatus.FAILED,
                errorMessage = e.message ?: "Download failed"
            )
            upsertItem(context, current, persist = true)
        } finally {
            activeConns.remove(dlId)
            activeJobs.remove(dlId)
            if (cancelledIds.contains(dlId)) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }

    private fun downloadDirectFile(
        downloadId: String,
        url: String,
        referer: String,
        outFile: File,
        onProgress: (Int, Long, Long) -> Unit
    ): Long {
        val clen = if (url.contains("googlevideo.com", true)) {
            runCatching { Uri.parse(url).getQueryParameter("clen")?.toLongOrNull() }.getOrNull()
        } else null
        if (clen != null && clen > 0L) {
            return downloadChunkedGoogleVideo(downloadId, url, referer, clen, outFile, onProgress)
        }

        val conn = openGet(url, referer, downloadId)
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            val total = conn.contentLengthLong.coerceAtLeast(0L)
            var done = 0L
            val buf = ByteArray(64 * 1024)
            var lastTick = 0L

            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    while (true) {
                        checkNotCancelled(downloadId)
                        val read = input.read(buf)
                        if (read <= 0) break
                        checkNotCancelled(downloadId)
                        output.write(buf, 0, read)
                        done += read
                        val now = System.currentTimeMillis()
                        if (now - lastTick > 300L) {
                            lastTick = now
                            val pct = if (total > 0) ((done * 100) / total).toInt() else 15
                            onProgress(pct, done, total)
                        }
                    }
                }
            }
            if (done <= 0L) throw IllegalStateException("Empty video response")
            return done
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun downloadChunkedGoogleVideo(
        downloadId: String,
        url: String,
        referer: String,
        totalBytes: Long,
        outFile: File,
        onProgress: (Int, Long, Long) -> Unit
    ): Long {
        val chunkSize = 512L * 1024L
        var pos = 0L
        var lastTick = 0L
        val buf = ByteArray(64 * 1024)
        FileOutputStream(outFile).use { output ->
            while (pos < totalBytes) {
                checkNotCancelled(downloadId)
                val end = minOf(totalBytes - 1L, pos + chunkSize - 1L)
                var chunkDone = false
                var lastErr: Throwable? = null
                val delays = longArrayOf(0L, 250L, 600L)
                for (attempt in delays.indices) {
                    checkNotCancelled(downloadId)
                    if (delays[attempt] > 0L) {
                        runCatching { Thread.sleep(delays[attempt]) }
                    }
                    val startPos = pos
                    val conn = openGet(url, referer, downloadId, mapOf("Range" to "bytes=$startPos-$end"))
                    try {
                        if (conn.responseCode !in 200..299) {
                            throw IllegalStateException("HTTP ${conn.responseCode}")
                        }
                        var chunkRead = 0L
                        conn.inputStream.use { input ->
                            while (true) {
                                checkNotCancelled(downloadId)
                                val read = input.read(buf)
                                if (read <= 0) break
                                checkNotCancelled(downloadId)
                                output.write(buf, 0, read)
                                pos += read
                                chunkRead += read
                                val now = System.currentTimeMillis()
                                if (now - lastTick > 250L) {
                                    lastTick = now
                                    val pct = ((pos * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                    onProgress(pct, pos, totalBytes)
                                }
                            }
                        }
                        if (chunkRead > 0L) {
                            chunkDone = true
                            break
                        }
                        lastErr = IllegalStateException("Truncated chunk at $startPos")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        lastErr = t
                    } finally {
                        runCatching { conn.disconnect() }
                    }
                }
                if (!chunkDone) {
                    throw lastErr ?: IllegalStateException("Chunk download failed at $pos")
                }
            }
        }
        onProgress(100, pos, totalBytes)
        return pos
    }

    private fun resolveUrl(base: String, ref: String): String {
        if (ref.startsWith("http://", true) || ref.startsWith("https://", true)) return ref
        return URL(URL(base), ref).toString()
    }

    private fun fetchText(url: String, referer: String, downloadId: String = ""): String {
        val conn = openGet(url, referer, downloadId)
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Playlist HTTP ${conn.responseCode}")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun fetchTextWithMirrorFailover(url: String, referer: String, downloadId: String = ""): Pair<String, String> {
        var curUrl: String? = url
        val tried = mutableSetOf<String>()
        var lastErr: Exception? = null
        while (!curUrl.isNullOrBlank()) {
            checkNotCancelled(downloadId)
            try {
                return curUrl to fetchText(curUrl, referer, downloadId)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastErr = e
                curUrl = null
            }
        }
        throw lastErr ?: IllegalStateException("Unable to fetch playlist")
    }

    private fun downloadHlsPlaylist(
        downloadId: String,
        masterUrl: String,
        referer: String,
        dir: File,
        localPlaylist: File,
        preferredAudioUrl: String = "",
        onProgress: (Int, Long) -> Unit
    ): Long {
        var (playlistUrl, playlistText) = fetchTextWithMirrorFailover(masterUrl, referer, downloadId)
        var detectedAudioUrl = preferredAudioUrl

        // If master playlist, pick best quality stream variant & default audio track
        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            val lines = playlistText.lines()
            if (detectedAudioUrl.isBlank()) {
                for (raw in lines) {
                    val l = raw.trim()
                    if (l.startsWith("#EXT-X-MEDIA") && l.contains("TYPE=AUDIO", true)) {
                        val u = Regex("""URI="([^"]+)"""").find(l)?.groupValues?.getOrNull(1)
                        if (!u.isNullOrBlank()) {
                            detectedAudioUrl = resolveUrl(playlistUrl, u)
                            if (l.contains("DEFAULT=YES", true)) break
                        }
                    }
                }
            }
            var bestBw = -1L
            var bestVariant = ""
            for (i in lines.indices) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    val nextUrl = lines.drop(i + 1).firstOrNull { it.trim().isNotBlank() && !it.trim().startsWith("#") }?.trim()
                    if (!nextUrl.isNullOrBlank() && bw >= bestBw) {
                        bestBw = bw
                        bestVariant = resolveUrl(playlistUrl, nextUrl)
                    }
                }
            }
            if (bestVariant.isNotBlank()) {
                val fetched = fetchTextWithMirrorFailover(bestVariant, referer, downloadId)
                playlistUrl = fetched.first
                playlistText = fetched.second
            }
        }

        if (detectedAudioUrl.isBlank()) {
            return downloadSingleMediaPlaylist(downloadId, playlistUrl, playlistText, referer, dir, localPlaylist, "seg", onProgress)
        }

        val videoFile = File(dir, "video.m3u8")
        val audioFile = File(dir, "audio.m3u8")
        var videoBytes = 0L
        var audioBytes = 0L

        videoBytes = downloadSingleMediaPlaylist(downloadId, playlistUrl, playlistText, referer, dir, videoFile, "vseg") { pct, done ->
            onProgress((pct * 80) / 100, done)
        }
        val (resolvedAudioUrl, audioText) = fetchTextWithMirrorFailover(detectedAudioUrl, referer, downloadId)
        audioBytes = downloadSingleMediaPlaylist(downloadId, resolvedAudioUrl, audioText, referer, dir, audioFile, "aseg") { pct, done ->
            onProgress(80 + (pct * 19) / 100, videoBytes + done)
        }

        localPlaylist.writeText(
            """
            #EXTM3U
            #EXT-X-VERSION:6
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="Audio",DEFAULT=YES,AUTOSELECT=YES,URI="audio.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,AUDIO="audio"
            video.m3u8
            """.trimIndent(),
            Charsets.UTF_8
        )
        return videoBytes + audioBytes
    }

    private fun downloadSingleMediaPlaylist(
        downloadId: String,
        playlistUrl: String,
        playlistText: String,
        referer: String,
        dir: File,
        outPlaylistFile: File,
        segPrefix: String,
        onProgress: (Int, Long) -> Unit
    ): Long {

        val lines = playlistText.lines()
        val segmentUrls = mutableListOf<String>()
        val keyReplacements = LinkedHashMap<String, String>()
        var keyCounter = 0

        for (rawLine in lines) {
            checkNotCancelled(downloadId)
            val line = rawLine.trim()
            if (line.startsWith("#EXT-X-KEY") && line.contains("URI=\"")) {
                val origUri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                if (!origUri.isNullOrBlank() && !keyReplacements.containsKey(origUri)) {
                    val absKeyUrl = resolveUrl(playlistUrl, origUri)
                    val keyName = "key_${keyCounter++}.bin"
                    val keyConn = openGet(absKeyUrl, referer, downloadId)
                    try {
                        if (keyConn.responseCode in 200..299) {
                            keyConn.inputStream.use { inp -> FileOutputStream(File(dir, keyName)).use { out -> inp.copyTo(out) } }
                            keyReplacements[origUri] = keyName
                        }
                    } finally {
                        runCatching { keyConn.disconnect() }
                    }
                }
            } else if (line.isNotBlank() && !line.startsWith("#")) {
                segmentUrls.add(resolveUrl(playlistUrl, line))
            }
        }

        if (segmentUrls.isEmpty()) {
            throw IllegalStateException("No segments found in HLS playlist")
        }

        var totalBytes = 0L
        var segIdx = 0
        val outManifest = StringBuilder()

        for (rawLine in lines) {
            checkNotCancelled(downloadId)
            val line = rawLine.trim()
            when {
                line.startsWith("#EXT-X-KEY") -> {
                    var patched = line
                    for ((orig, localKey) in keyReplacements) {
                        patched = patched.replace(orig, localKey)
                    }
                    outManifest.appendLine(patched)
                }
                line.startsWith("#EXT-X-MAP") && line.contains("URI=\"") -> {
                    val mapUri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    if (!mapUri.isNullOrBlank()) {
                        val absMap = resolveUrl(playlistUrl, mapUri)
                        val mapFile = File(dir, "init.mp4")
                        totalBytes += downloadSegmentWithRetry(downloadId, absMap, referer, mapFile)
                        outManifest.appendLine(line.replace(mapUri, "init.mp4"))
                    } else {
                        outManifest.appendLine(line)
                    }
                }
                line.isNotBlank() && !line.startsWith("#") -> {
                    val segUrl = resolveUrl(playlistUrl, line)
                    val localName = "${segPrefix}_%05d.ts".format(segIdx)
                    val segFile = File(dir, localName)
                    totalBytes += downloadSegmentWithRetry(downloadId, segUrl, referer, segFile)
                    outManifest.appendLine(localName)
                    segIdx++
                    val pct = ((segIdx * 100) / segmentUrls.size).coerceIn(1, 99)
                    if (segIdx % 2 == 0 || segIdx == segmentUrls.size) {
                        onProgress(pct, totalBytes)
                    }
                }
                else -> outManifest.appendLine(rawLine)
            }
        }

        outPlaylistFile.writeText(outManifest.toString(), Charsets.UTF_8)
        return totalBytes
    }

    private fun downloadSegmentWithRetry(downloadId: String, url: String, referer: String, outFile: File): Long {
        var lastErr: Exception? = null
        repeat(2) {
            checkNotCancelled(downloadId)
            try {
                val conn = openGet(url, referer, downloadId)
                try {
                    if (conn.responseCode in 200..299) {
                        var written = 0L
                        conn.inputStream.use { inp ->
                            FileOutputStream(outFile).use { out ->
                                val buf = ByteArray(32 * 1024)
                                while (true) {
                                    checkNotCancelled(downloadId)
                                    val r = inp.read(buf)
                                    if (r <= 0) break
                                    out.write(buf, 0, r)
                                    written += r
                                }
                            }
                        }
                        if (written > 0L) return written
                    } else {
                        lastErr = IllegalStateException("Segment HTTP ${conn.responseCode}")
                    }
                } finally {
                    runCatching { conn.disconnect() }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw lastErr ?: IllegalStateException("Segment download failed")
    }

    private fun upsertItem(context: Context, item: OfflineMediaItem, persist: Boolean) {
        synchronized(lock) {
            val current = _itemsFlow.value.toMutableList()
            val idx = current.indexOfFirst { it.id == item.id }
            if (idx >= 0) {
                current[idx] = item
            } else {
                current.add(0, item)
            }
            _itemsFlow.value = current
            if (persist) {
                writeIndexToDisk(context, current)
            }
        }
    }

    private fun readIndexFromDisk(context: Context): List<OfflineMediaItem> {
        val file = File(File(context.filesDir, DIR_NAME), INDEX_FILE)
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            val out = ArrayList<OfflineMediaItem>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val status = runCatching { DownloadStatus.valueOf(o.optString("status")) }
                    .getOrDefault(DownloadStatus.FAILED)
                out.add(
                    OfflineMediaItem(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        showTitle = o.optString("showTitle"),
                        posterUrl = o.optString("posterUrl"),
                        localPath = o.optString("localPath"),
                        subtitleLocalPath = o.optString("subtitleLocalPath"),
                        subtitleLabel = o.optString("subtitleLabel"),
                        subtitleLang = o.optString("subtitleLang"),
                        status = status,
                        progress = o.optInt("progress", 0),
                        bytesDownloaded = o.optLong("bytesDownloaded", 0L),
                        totalBytes = o.optLong("totalBytes", 0L),
                        isHls = o.optBoolean("isHls", false),
                        isShort = o.optBoolean("isShort", false),
                        isAudio = o.optBoolean("isAudio", false),
                        createdAtMs = o.optLong("createdAtMs", 0L),
                        errorMessage = o.optString("errorMessage")
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeIndexToDisk(context: Context, items: List<OfflineMediaItem>) {
        try {
            val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
            val arr = JSONArray()
            for (item in items) {
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("showTitle", item.showTitle)
                        put("posterUrl", item.posterUrl)
                        put("localPath", item.localPath)
                        put("subtitleLocalPath", item.subtitleLocalPath)
                        put("subtitleLabel", item.subtitleLabel)
                        put("subtitleLang", item.subtitleLang)
                        put("status", item.status.name)
                        put("progress", item.progress)
                        put("bytesDownloaded", item.bytesDownloaded)
                        put("totalBytes", item.totalBytes)
                        put("isHls", item.isHls)
                        put("isShort", item.isShort)
                        put("isAudio", item.isAudio)
                        put("createdAtMs", item.createdAtMs)
                        put("errorMessage", item.errorMessage)
                    }
                )
            }
            File(dir, INDEX_FILE).writeText(arr.toString(), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Write index failed: ${e.message}")
        }
    }
}
