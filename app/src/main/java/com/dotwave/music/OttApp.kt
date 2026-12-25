package com.dotwave.music

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.dotwave.music.music.YouTubeNewPipeSource
import com.dotwave.music.player.PlayerMediaCache
import com.dotwave.music.utils.NetClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OttApp : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        YouTubeNewPipeSource.initContext(applicationContext)
        appScope.launch {
            runCatching { NetClient.prewarmDomains() }
            runCatching { YouTubeNewPipeSource.warmUp() }
            runCatching { PlayerMediaCache.warmUp(applicationContext) }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { NetClient.imageClient }
            .allowRgb565(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(120L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(100)
            .build()
    }
}
