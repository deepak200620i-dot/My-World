package com.myworld.core.media

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * Provides a memory-bounded Coil ImageLoader tuned for low-RAM Android smartphones.
 */
object BoundedImageLoaderFactory {
    private const val MAX_DISK_CACHE_BYTES = 100L * 1024L * 1024L // 100 MB bounded disk cache

    fun create(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.15) // Cap image heap cache at 15% of app memory
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("myworld_image_cache"))
                    .maxSizeBytes(MAX_DISK_CACHE_BYTES)
                    .build()
            }
            .crossfade(false)
            .build()
    }
}
