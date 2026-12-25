package com.dotwave.music.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Shared Media3 SimpleCache (120 MB LRU disk cache) matching Netplay's fast seek/replay/HLS buffering.
 * Always falls back silently on cache errors so disk space or corruption never breaks playback.
 */
@OptIn(UnstableApi::class)
object PlayerMediaCache {

    private const val MAX_CACHE_BYTES = 120L * 1024L * 1024L

    @Volatile
    private var cacheInstance: SimpleCache? = null

    fun warmUp(context: Context) {
        getCache(context)
    }

    @Synchronized
    fun getCache(context: Context): SimpleCache? {
        cacheInstance?.let { return it }
        return try {
            val dir = File(context.applicationContext.cacheDir, "exo_stream_cache")
            if (!dir.exists()) dir.mkdirs()
            val db = StandaloneDatabaseProvider(context.applicationContext)
            SimpleCache(dir, LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES), db).also {
                cacheInstance = it
            }
        } catch (_: Exception) {
            null
        }
    }

    fun wrapDataSourceFactory(
        context: Context,
        upstreamFactory: DataSource.Factory
    ): DataSource.Factory {
        val cache = getCache(context) ?: return upstreamFactory
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
}
