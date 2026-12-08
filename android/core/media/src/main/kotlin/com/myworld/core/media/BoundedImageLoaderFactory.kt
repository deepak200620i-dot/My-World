package com.myworld.core.media

import android.app.ActivityManager
import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * Provides a memory-bounded Coil ImageLoader tuned for low-RAM Android smartphones.
 */
object BoundedImageLoaderFactory {
    private const val LOW_RAM_DISK_CACHE_BYTES = 40L * 1024L * 1024L // 40 MB on low-RAM devices
    private const val DEFAULT_DISK_CACHE_BYTES = 100L * 1024L * 1024L // 100 MB bounded disk cache

    fun create(context: Context): ImageLoader {
        val isLowRam = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        val memoryPercent = if (isLowRam) 0.10 else 0.15
        val diskBytes = if (isLowRam) LOW_RAM_DISK_CACHE_BYTES else DEFAULT_DISK_CACHE_BYTES

        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(memoryPercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("myworld_image_cache"))
                    .maxSizeBytes(diskBytes)
                    .build()
            }
            .crossfade(false)
            .build()
    }
}
