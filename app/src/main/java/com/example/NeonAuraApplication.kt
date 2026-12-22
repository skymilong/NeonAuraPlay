package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.network.SharedHttpClientPool
import java.io.File

/**
 * Custom Application configuring a bounded, high-efficiency Coil ImageLoader:
 * - Capped memory cache (18% of heap) to prevent bitmap accumulation during long media browsing.
 * - 80 MB disk cache with `respectCacheHeaders(false)` so Jellyfin & chart covers stay cached locally.
 * - Shares OkHttp's unified connection/dispatcher pool via [SharedHttpClientPool.coilClient].
 */
class NeonAuraApplication : Application(), ImageLoaderFactory {

    @Volatile
    private var imageLoaderRef: ImageLoader? = null

    override fun newImageLoader(): ImageLoader {
        val loader = ImageLoader.Builder(this)
            .okHttpClient(SharedHttpClientPool.coilClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .strongReferencesEnabled(true)
                    .weakReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_image_cache"))
                    .maxSizeBytes(80L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(160)
            .build()
        imageLoaderRef = loader
        return loader
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            imageLoaderRef?.memoryCache?.clear()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        imageLoaderRef?.memoryCache?.clear()
    }
}
