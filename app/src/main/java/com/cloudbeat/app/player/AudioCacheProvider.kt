package com.cloudbeat.app.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.io.File

@OptIn(UnstableApi::class)
object AudioCacheProvider {
    private const val MAX_CACHE_BYTES = 500L * 1024L * 1024L // 500 MB LRU stream cache

    @Volatile
    private var cache: SimpleCache? = null

    fun getCache(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: run {
                val cacheDir = File(context.applicationContext.cacheDir, "audio_stream_cache")
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
                val dbProvider = StandaloneDatabaseProvider(context.applicationContext)
                SimpleCache(cacheDir, evictor, dbProvider).also { cache = it }
            }
        }
    }

    fun buildDataSourceFactory(
        context: Context,
        okHttpClient: OkHttpClient,
        enableCacheProvider: () -> Boolean
    ): DataSource.Factory {
        val httpFactory = OkHttpDataSource.Factory(okHttpClient)
        val upstreamFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
        val simpleCache = getCache(context)

        return DataSource.Factory {
            if (enableCacheProvider()) {
                CacheDataSource.Factory()
                    .setCache(simpleCache)
                    .setUpstreamDataSourceFactory(upstreamFactory)
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()
            } else {
                upstreamFactory.createDataSource()
            }
        }
    }

    fun cacheSizeBytes(context: Context): Long {
        val cacheDir = File(context.applicationContext.cacheDir, "audio_stream_cache")
        if (!cacheDir.exists()) return 0L
        return cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearCache(context: Context) {
        runCatching {
            val simpleCache = getCache(context)
            simpleCache.keys.toList().forEach { key ->
                runCatching { simpleCache.removeResource(key) }
            }
        }
    }
}
